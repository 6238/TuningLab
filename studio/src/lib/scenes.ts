import type { ActivitySpan } from "./types";

const WIDTH = 160;
const HEIGHT = 90;
const STEP = 0.25;

const wait = (video: HTMLVideoElement, event: string) =>
  new Promise<void>((resolve, reject) => {
    const ok = () => {
      video.removeEventListener(event, ok);
      video.removeEventListener("error", fail);
      resolve();
    };
    const fail = () => {
      video.removeEventListener(event, ok);
      video.removeEventListener("error", fail);
      reject(new Error("video failed"));
    };
    video.addEventListener(event, ok);
    video.addEventListener("error", fail);
  });

const seek = async (video: HTMLVideoElement, time: number) => {
  if (Math.abs(video.currentTime - time) < 0.01) {
    return;
  }
  const done = wait(video, "seeked");
  video.currentTime = time;
  await done;
};

const mad = (a: Uint8ClampedArray, b: Uint8ClampedArray) => {
  let sum = 0;
  const n = Math.min(a.length, b.length);
  for (let i = 0; i < n; i += 4) {
    sum += Math.abs(a[i] - b[i]) + Math.abs(a[i + 1] - b[i + 1]) + Math.abs(a[i + 2] - b[i + 2]);
  }
  return sum / (n * 0.75);
};

export const analyzeFootage = async (
  file: File,
  onProgress: (progress: number) => void,
): Promise<{ duration: number; spans: ActivitySpan[] }> => {
  const url = URL.createObjectURL(file);
  const video = document.createElement("video");
  video.muted = true;
  video.playsInline = true;
  video.preload = "auto";
  video.src = url;

  await wait(video, "loadedmetadata");

  const canvas = document.createElement("canvas");
  canvas.width = WIDTH;
  canvas.height = HEIGHT;
  const ctx = canvas.getContext("2d", { willReadFrequently: true });
  if (!ctx) {
    throw new Error("No 2D context");
  }

  const duration = video.duration;
  const samples: number[] = [];
  let previous: Uint8ClampedArray | null = null;
  const times: number[] = [];

  for (let t = 0, i = 0; t < duration; t += STEP, i++) {
    await seek(video, Math.min(t, duration - 0.05));
    ctx.drawImage(video, 0, 0, WIDTH, HEIGHT);
    const pixels = ctx.getImageData(0, 0, WIDTH, HEIGHT).data;
    times.push(t);
    if (previous) {
      samples.push(mad(previous, pixels));
    } else {
      samples.push(0);
    }
    previous = new Uint8ClampedArray(pixels);
    if (i % 4 === 0) {
      onProgress(t / duration);
    }
  }

  URL.revokeObjectURL(url);
  onProgress(1);

  const sorted = [...samples].sort((a, b) => a - b);
  const p70 = sorted[Math.floor(sorted.length * 0.7)] ?? 8;
  const threshold = Math.max(7, p70 * 1.15);

  const spans: ActivitySpan[] = [];
  let open: { start: number; mads: number[] } | null = null;

  const flush = (end: number) => {
    if (!open) {
      return;
    }
    const meanMad = open.mads.reduce((a, b) => a + b, 0) / open.mads.length;
    if (end - open.start >= 0.35) {
      spans.push({ start: open.start, end, meanMad });
    }
    open = null;
  };

  times.forEach((t, i) => {
    const active = samples[i] >= threshold;
    if (active) {
      if (!open) {
        open = { start: t, mads: [samples[i]] };
      } else {
        open.mads.push(samples[i]);
      }
    } else if (open && t - (open.start + open.mads.length * STEP) > 0.55) {
      flush(t);
    }
  });
  flush(duration);

  const merged: ActivitySpan[] = [];
  for (const span of spans) {
    const last = merged[merged.length - 1];
    if (last && span.start - last.end < 0.5) {
      last.end = span.end;
      last.meanMad = (last.meanMad + span.meanMad) / 2;
    } else {
      merged.push({ ...span });
    }
  }

  return { duration, spans: merged };
};
