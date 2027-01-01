"""Builds a chunky low-poly tank: Hull (with tracks) and Turret (with cannon) as separate objects.
The front faces -Y. Change the colours and sizes below, then run again."""
import math
import os
import bmesh
import bpy
from mathutils import Matrix, Vector

def hex_colour(code):
    def linear(c):
        return c / 12.92 if c <= 0.04045 else ((c + 0.055) / 1.055) ** 2.4
    return tuple(linear(int(code[i:i + 2], 16) / 255) for i in (0, 2, 4)) + (1.0,)

def material(name, code, glow=0.0):
    m = bpy.data.materials.get(name) or bpy.data.materials.new(name)
    m.use_nodes = True
    shader = m.node_tree.nodes["Principled BSDF"]
    shader.inputs["Base Color"].default_value = hex_colour(code)
    shader.inputs["Roughness"].default_value = 0.75
    if glow:
        shader.inputs["Emission Color"].default_value = hex_colour(code)
        shader.inputs["Emission Strength"].default_value = glow
    m.diffuse_color = hex_colour(code)
    return m

# Start from an empty scene.
bpy.ops.wm.read_factory_settings(use_empty=True)
ARMOUR = material("Armour", "5E7F32")
DARK = material("Dark", "34363A")
TRACK = material("Track", "1C1D1F")
LIGHT = material("Light", "FFD75A", glow=2.5)

def finish(name, bm, mat, bevel):
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    mesh = bpy.data.meshes.new(name)
    bm.to_mesh(mesh)
    bm.free()
    mesh.materials.append(mat)
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    if bevel:
        mod = obj.modifiers.new("Bevel", "BEVEL")
        mod.width, mod.segments, mod.limit_method = bevel, 1, "ANGLE"
    return obj

def solid(name, bottom, top, mat, bevel=0.05):
    """A closed shape between two outlines with the same number of points."""
    bm = bmesh.new()
    a = [bm.verts.new(p) for p in bottom]
    b = [bm.verts.new(p) for p in top]
    bm.faces.new(a)
    bm.faces.new(b)
    for i in range(len(a)):
        j = (i + 1) % len(a)
        bm.faces.new((a[i], a[j], b[j], b[i]))
    return finish(name, bm, mat, bevel)

def side_profile(name, points, x0, x1, mat, bevel=0.05):
    """Extrudes a side view, given as (y, z) points, from x0 to x1."""
    return solid(name, [(x0, y, z) for y, z in points], [(x1, y, z) for y, z in points], mat, bevel)

def outline(half_x, front_y, back_y, z, corner):
    """A rectangle with cut corners, seen from above."""
    c, x = corner, half_x
    return [(-x + c, front_y, z), (x - c, front_y, z), (x, front_y + c, z), (x, back_y - c, z),
            (x - c, back_y, z), (-x + c, back_y, z), (-x, back_y - c, z), (-x, front_y + c, z)]

def cylinder(name, start, end, r0, r1, mat, sides=12, bevel=0.025):
    start, end = Vector(start), Vector(end)
    turn = Vector((0, 0, 1)).rotation_difference(end - start).to_matrix()
    def ring(centre, radius):
        return [centre + turn @ Vector((radius * math.cos(i * math.tau / sides),
                                        radius * math.sin(i * math.tau / sides), 0)) for i in range(sides)]
    return solid(name, ring(start, r0), ring(end, r1), mat, bevel)

def rivet(at, normal=(0, 0, 1), radius=0.055):
    bm = bmesh.new()
    bmesh.ops.create_icosphere(bm, subdivisions=1, radius=radius)
    turn = Vector((0, 0, 1)).rotation_difference(Vector(normal)).to_matrix().to_4x4()
    bmesh.ops.transform(bm, matrix=Matrix.Translation(at) @ turn @ Matrix.Diagonal((1, 1, 0.6, 1)), verts=bm.verts)
    return finish("Rivet", bm, DARK, 0)

def join(parts, name, origin):
    """Applies bevels, merges the parts and puts the pivot at origin."""
    deps = bpy.context.evaluated_depsgraph_get()
    for obj in parts:
        mesh = bpy.data.meshes.new_from_object(obj.evaluated_get(deps))
        obj.modifiers.clear()
        obj.data = mesh
    bpy.ops.object.select_all(action="DESELECT")
    for obj in parts:
        obj.select_set(True)
    bpy.context.view_layer.objects.active = parts[0]
    bpy.ops.object.join()
    result = bpy.context.active_object
    result.name = result.data.name = name
    bpy.context.scene.cursor.location = origin
    bpy.ops.object.origin_set(type="ORIGIN_CURSOR")
    return result

# ---- Hull and tracks ----
hull = [side_profile("Body", [(-1.25, 0.42), (-1.38, 0.66), (-0.95, 0.98), (1.2, 0.98), (1.32, 0.7), (1.15, 0.36), (-1.0, 0.36)],
                     -0.72, 0.72, ARMOUR, 0.07)]
for s in (-1, 1):
    track = [(-1.15, 0.02), (1.05, 0.02), (1.36, 0.2), (1.38, 0.5), (1.15, 0.68), (-1.2, 0.68), (-1.43, 0.48), (-1.42, 0.2)]
    hull.append(side_profile("Track", track, s * 0.74, s * 1.2, TRACK, 0.05))
    for y in (-0.95, -0.32, 0.32, 0.95):
        hull.append(cylinder("Wheel", (s * 1.17, y, 0.31), (s * 1.245, y, 0.31), 0.25, 0.25, DARK))
        hull.append(cylinder("Hub", (s * 1.24, y, 0.31), (s * 1.29, y, 0.31), 0.09, 0.07, ARMOUR, 8))
    fender = [(-1.48, 0.58), (-1.48, 0.82), (-1.05, 1.08), (1.28, 1.08), (1.45, 0.88), (1.45, 0.62)]
    hull.append(side_profile("Fender", fender, s * 0.6, s * 1.3, ARMOUR, 0.07))
    for y in (-0.8, 0.15, 1.05):
        hull.append(rivet((s * 1.13, y, 1.08)))
        hull.append(rivet((s * 1.3, y, 0.84), (s, 0, 0)))
    hull.append(cylinder("Lamp", (s * 0.95, -1.44, 0.72), (s * 0.95, -1.57, 0.72), 0.18, 0.17, DARK, 10))
    hull.append(cylinder("Glow", (s * 0.95, -1.56, 0.72), (s * 0.95, -1.595, 0.72), 0.11, 0.09, LIGHT, 10, 0))
hull_object = join(hull, "Hull", (0, 0, 0))

# ---- Turret and cannon ----
turret = [cylinder("Ring", (0, 0.1, 0.96), (0, 0.1, 1.09), 0.74, 0.74, DARK, 16),
          solid("Shell", outline(0.8, -0.66, 0.9, 1.07, 0.24), outline(0.58, -0.44, 0.7, 1.8, 0.18), ARMOUR, 0.07),
          cylinder("Mantlet", (0, -0.5, 1.42), (0, -0.86, 1.42), 0.4, 0.37, DARK),
          cylinder("Barrel", (0, -0.8, 1.42), (0, -1.38, 1.42), 0.25, 0.28, DARK),
          cylinder("Bore", (0, -1.37, 1.42), (0, -1.40, 1.42), 0.16, 0.16, TRACK, 12, 0),
          cylinder("HatchRim", (0, 0.18, 1.78), (0, 0.18, 1.88), 0.38, 0.36, DARK, 14),
          cylinder("Hatch", (0, 0.18, 1.86), (0, 0.18, 1.98), 0.29, 0.2, ARMOUR, 14)]
for s in (-1, 1):
    turret.append(cylinder("Handle", (s * 0.09, 0.18, 1.96), (s * 0.09, 0.18, 2.06), 0.022, 0.022, DARK, 6, 0))
    for x, y in ((0.42, -0.34), (0.42, 0.58)):
        turret.append(rivet((s * x, y, 1.8)))
turret.append(cylinder("HandleBar", (-0.11, 0.18, 2.06), (0.11, 0.18, 2.06), 0.025, 0.025, DARK, 6, 0))
turret_object = join(turret, "Turret", (0, 0.1, 1.0))
turret_object.parent = hull_object
turret_object.matrix_parent_inverse = hull_object.matrix_world.inverted()

# ---- Save and export ----
folder = os.path.dirname(os.path.abspath(__file__))
bpy.ops.export_scene.fbx(filepath=os.path.join(folder, "model.fbx"), object_types={"MESH"},
                         apply_scale_options="FBX_SCALE_ALL", bake_space_transform=True)
triangles = sum(len(p.vertices) - 2 for o in (hull_object, turret_object) for p in o.data.polygons)
print("TRIANGLES", triangles)

# ---- Preview picture ----
scene = bpy.context.scene
camera = bpy.data.objects.new("Camera", bpy.data.cameras.new("Camera"))
scene.collection.objects.link(camera)
camera.data.type, camera.data.ortho_scale = "ORTHO", 4.3
target = Vector((0, -0.05, 0.9))
camera.location = target + Vector((-1.0, -1.35, 0.95)).normalized() * 10
camera.rotation_euler = (target - camera.location).to_track_quat("-Z", "Y").to_euler()
scene.camera = camera
for name, angle, strength in (("Key", (48, 0, 12), 3.2), ("Fill", (60, 0, -75), 1.0)):
    sun = bpy.data.objects.new(name, bpy.data.lights.new(name, "SUN"))
    sun.data.energy = strength
    sun.rotation_euler = [math.radians(a) for a in angle]
    scene.collection.objects.link(sun)
scene.world = bpy.data.worlds.new("World")
scene.world.use_nodes = True
background = scene.world.node_tree.nodes["Background"]
background.inputs["Color"].default_value = (1, 1, 1, 1)
background.inputs["Strength"].default_value = 0.35
scene.render.film_transparent = True
scene.view_settings.view_transform = "Standard"
scene.render.resolution_x = scene.render.resolution_y = 900
bpy.ops.wm.save_as_mainfile(filepath=os.path.join(folder, "model.blend"))
scene.render.filepath = os.path.join(folder, "preview.png")
bpy.ops.render.render(write_still=True)
