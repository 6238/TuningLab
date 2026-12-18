import type { SpokenWord } from "./types";

export const transcribeVoice = async (
  blob: Blob,
  onStatus: (status: string) => void,
): Promise<SpokenWord[]> => {
  const {
    canUseWhisperWebGpu,
    clearStaleModels,
    downloadWhisperModel,
    resampleTo16Khz,
    transcribe,
  } = await import("@remotion/whisper-webgpu");

  const ok = await canUseWhisperWebGpu();
  if (!ok.supported) {
    throw new Error(ok.detailedReason);
  }

  onStatus("Downloading Whisper tiny.en (once)…");
  await clearStaleModels();
  await downloadWhisperModel({ model: "tiny.en" });

  onStatus("Resampling audio…");
  const waveform = await resampleTo16Khz({ file: new File([blob], "voice.webm") });

  onStatus("Transcribing…");
  const transcription = await transcribe({
    channelWaveform: waveform,
    model: "tiny.en",
    language: "en",
  });

  return transcription.words.map((word) => ({
    word: word.text,
    start: word.startInSeconds,
    end: word.endInSeconds,
  }));
};
