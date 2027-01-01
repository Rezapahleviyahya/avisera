"use client";

const MAX_BYTES = 4_000_000;

/** An optional reference picture, read as a data URL. */
export function ImageInput({ value, onChange, onError }: {
  value: string | undefined;
  onChange: (image: string | undefined) => void;
  onError: (message: string) => void;
}) {
  return (
    <div className="flex flex-wrap items-center gap-2 text-sm">
      {value ? (
        <>
          {/* A local data URL, so next/image has nothing to optimise. */}
          {/* eslint-disable-next-line @next/next/no-img-element */}
          <img src={value} alt="Reference" className="size-16 rounded border border-line object-cover" />
          <button type="button" className="link" onClick={() => onChange(undefined)}>
            Remove picture
          </button>
        </>
      ) : (
        <label className="flex flex-wrap items-center gap-2 text-muted">
          Reference picture (optional)
          <input
            type="file"
            accept="image/png,image/jpeg,image/webp"
            className="max-w-full text-sm"
            onChange={(e) => {
              const file = e.target.files?.[0];
              if (!file) return;
              if (file.size > MAX_BYTES) return onError("The picture must be under 4 MB.");
              const reader = new FileReader();
              reader.onload = () => onChange(reader.result as string);
              reader.readAsDataURL(file);
            }}
          />
        </label>
      )}
    </div>
  );
}
