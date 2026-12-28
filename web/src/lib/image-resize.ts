/**
 * Phase 20 — client-side profile-picture preparation.
 *
 * Validates the picked file, then re-encodes it through a canvas at
 * most 512×512 (aspect preserved; the avatar UI crops with
 * object-cover) as WebP, falling back to JPEG where WebP encoding is
 * unavailable. Re-encoding also strips EXIF/GPS metadata. The result
 * is a plain File, so the existing multipart upload call shape
 * (POST /api/v1/me/profile/avatar, field "file") is unchanged.
 * If canvas decoding/encoding fails for any reason the original file
 * is returned untouched and the server stays the authority.
 */

export const AVATAR_MAX_DIMENSION = 512;
export const AVATAR_MAX_INPUT_BYTES = 10 * 1024 * 1024;
export const AVATAR_ACCEPTED_TYPES = ["image/jpeg", "image/png", "image/webp"];

export interface PreparedAvatar {
  file: File;
  /** True when the file was re-encoded/resized on the client. */
  resized: boolean;
  width: number | null;
  height: number | null;
}

/** Human-readable validation error, or null when the file is acceptable. */
export function validateAvatarFile(file: File): string | null {
  if (!file || file.size === 0) return "That file is empty — pick a JPG, PNG or WebP image.";
  if (!AVATAR_ACCEPTED_TYPES.includes(file.type)) {
    return `“${file.name || "That file"}” is not a supported image. Use a JPG, PNG or WebP picture.`;
  }
  if (file.size > AVATAR_MAX_INPUT_BYTES) {
    return `That image is ${(file.size / (1024 * 1024)).toFixed(1)} MB — pick one under 10 MB. It is shrunk to ${AVATAR_MAX_DIMENSION}px before upload.`;
  }
  return null;
}

async function decode(file: File): Promise<{ source: CanvasImageSource; width: number; height: number; close: () => void }> {
  if (typeof createImageBitmap === "function") {
    try {
      const bitmap = await createImageBitmap(file, { imageOrientation: "from-image" });
      return { source: bitmap, width: bitmap.width, height: bitmap.height, close: () => bitmap.close() };
    } catch {
      /* fall through to the <img> decoder */
    }
  }
  const url = URL.createObjectURL(file);
  try {
    const img = new Image();
    img.decoding = "async";
    await new Promise<void>((resolve, reject) => {
      img.onload = () => resolve();
      img.onerror = () => reject(new Error("decode failed"));
      img.src = url;
    });
    return {
      source: img,
      width: img.naturalWidth,
      height: img.naturalHeight,
      close: () => URL.revokeObjectURL(url),
    };
  } catch (err) {
    URL.revokeObjectURL(url);
    throw err;
  }
}

function canvasToBlob(canvas: HTMLCanvasElement, type: string, quality: number): Promise<Blob | null> {
  return new Promise((resolve) => canvas.toBlob(resolve, type, quality));
}

/**
 * Validate + shrink a picked profile picture. Throws Error with a
 * user-readable message on validation failure; on any canvas failure
 * it resolves with the original file instead of blocking the upload.
 */
export async function prepareAvatarFile(file: File): Promise<PreparedAvatar> {
  const invalid = validateAvatarFile(file);
  if (invalid) throw new Error(invalid);

  try {
    const { source, width, height, close } = await decode(file);
    try {
      if (!width || !height) throw new Error("decode failed");
      if (Math.min(width, height) < 64) {
        throw new Error(
          `That image is only ${width}×${height}px and will look blurry as a profile picture — pick one at least 64×64px.`,
        );
      }
      const scale = Math.min(1, AVATAR_MAX_DIMENSION / Math.max(width, height));
      const targetWidth = Math.max(1, Math.round(width * scale));
      const targetHeight = Math.max(1, Math.round(height * scale));

      const canvas = document.createElement("canvas");
      canvas.width = targetWidth;
      canvas.height = targetHeight;
      const ctx = canvas.getContext("2d");
      if (!ctx) throw new Error("canvas unavailable");
      // White backdrop so transparent PNGs do not turn black as JPEG.
      ctx.fillStyle = "#ffffff";
      ctx.fillRect(0, 0, targetWidth, targetHeight);
      ctx.imageSmoothingEnabled = true;
      ctx.imageSmoothingQuality = "high";
      ctx.drawImage(source, 0, 0, targetWidth, targetHeight);

      let blob = await canvasToBlob(canvas, "image/webp", 0.85);
      let type = "image/webp";
      let ext = "webp";
      if (!blob || blob.type !== "image/webp") {
        blob = await canvasToBlob(canvas, "image/jpeg", 0.85);
        type = "image/jpeg";
        ext = "jpg";
      }
      if (!blob) throw new Error("encode failed");
      // Backend upload limit is 2 MB; step quality down until under it
      // (a 512px photo is normally far below this already).
      for (const quality of [0.7, 0.55, 0.4]) {
        if (blob.size <= 2 * 1024 * 1024) break;
        const smaller = await canvasToBlob(canvas, type, quality);
        if (smaller) blob = smaller;
      }
      // Never upload something bigger than what the owner picked.
      if (blob.size >= file.size && scale === 1) {
        return { file, resized: false, width, height };
      }
      return {
        file: new File([blob], `avatar.${ext}`, { type, lastModified: Date.now() }),
        resized: true,
        width: targetWidth,
        height: targetHeight,
      };
    } finally {
      close();
    }
  } catch (err) {
    if (err instanceof Error && /blurry|supported|empty|MB/.test(err.message)) throw err;
    if (file.size > 2 * 1024 * 1024) {
      throw new Error(
        "That image could not be shrunk in this browser and is over the 2 MB upload limit — pick a smaller JPG, PNG or WebP.",
      );
    }
    return { file, resized: false, width: null, height: null };
  }
}

export function formatBytes(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}
