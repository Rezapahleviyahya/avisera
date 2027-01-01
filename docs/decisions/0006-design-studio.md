# 0006: 3D models from Blender scripts

Status: accepted, 2027-01-01

- A cloud model writes a Blender script from a style template (`resources/design/template.py`). Blender MCP is
  not used, because it runs code unguarded and results are harder to repeat.
- The user presses Run for every script. The Flatpak flags (`--sandbox --unshare=network`, one folder) are the
  security boundary. Output files that are links are ignored.
- Export copies only the FBX, so Unity's `.meta` file and scene references survive a replacement.
- Not limited: Blender's memory and disk use. A run is stopped after 5 minutes.
