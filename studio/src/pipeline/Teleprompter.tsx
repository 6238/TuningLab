import { useEffect, useMemo, useRef, useState } from "react";
import { allSentences } from "../lib/script";
import type { TutorialScript } from "../lib/types";

type Props = {
  script: TutorialScript;
  disabled?: boolean;
  onRecording: (blob: Blob) => void;
};

export const Teleprompter: React.FC<Props> = ({ script, disabled, onRecording }) => {
  const sentences = useMemo(() => allSentences(script), [script]);
  const words = useMemo(() => sentences.flatMap((s) => s.words), [sentences]);
  const [index, setIndex] = useState(0);
  const [recording, setRecording] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const recorder = useRef<MediaRecorder | null>(null);
  const chunks = useRef<Blob[]>([]);
  const stream = useRef<MediaStream | null>(null);

  const currentWord = words[Math.min(index, words.length - 1)] ?? "";
  const ahead = words.slice(index, index + 24).join(" ");
  const behind = words.slice(Math.max(0, index - 8), index).join(" ");

  useEffect(() => {
    return () => {
      stream.current?.getTracks().forEach((track) => track.stop());
    };
  }, []);

  const start = async () => {
    setError(null);
    setIndex(0);
    chunks.current = [];
    try {
      const mic = await navigator.mediaDevices.getUserMedia({
        audio: { echoCancellation: true, noiseSuppression: true },
      });
      stream.current = mic;
      const mime = MediaRecorder.isTypeSupported("audio/webm;codecs=opus")
        ? "audio/webm;codecs=opus"
        : "audio/webm";
      const rec = new MediaRecorder(mic, { mimeType: mime });
      rec.ondataavailable = (event) => {
        if (event.data.size > 0) {
          chunks.current.push(event.data);
        }
      };
      rec.onstop = () => {
        onRecording(new Blob(chunks.current, { type: rec.mimeType }));
        mic.getTracks().forEach((track) => track.stop());
      };
      rec.start(200);
      recorder.current = rec;
      setRecording(true);

      const Speech = window.SpeechRecognition ?? window.webkitSpeechRecognition;
      if (Speech) {
        const recognition = new Speech();
        recognition.continuous = true;
        recognition.interimResults = true;
        recognition.lang = "en-US";
        recognition.onresult = (event: SpeechRecognitionEvent) => {
          const said = Array.from(event.results)
            .map((result) => result[0].transcript.toLowerCase())
            .join(" ");
          let cursor = 0;
          let hit = 0;
          for (const word of words) {
            const at = said.indexOf(word, cursor);
            if (at === -1) {
              break;
            }
            cursor = at + word.length;
            hit += 1;
          }
          setIndex(Math.max(0, hit - 1));
        };
        recognition.start();
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : "Mic failed");
    }
  };

  const stop = () => {
    recorder.current?.stop();
    setRecording(false);
  };

  return (
    <div className="stack">
      <div className="prompt">
        <p className="eyebrow">{recording ? "Recording — keep going" : "Teleprompter"}</p>
        <p className="behind">{behind}</p>
        <p className="current">{currentWord}</p>
        <p className="ahead">{ahead}</p>
      </div>
      <div className="row">
        {!recording ? (
          <button type="button" className="primary" disabled={disabled} onClick={() => void start()}>
            Record voiceover
          </button>
        ) : (
          <button type="button" className="stop" onClick={stop}>
            Stop
          </button>
        )}
        <button
          type="button"
          className="ghost"
          onClick={() => setIndex((i) => Math.min(words.length - 1, i + 1))}
        >
          Next word
        </button>
        <span className="hint">
          {index + 1} / {words.length}
        </span>
        {error ? <span className="error">{error}</span> : null}
      </div>
    </div>
  );
};

declare global {
  interface Window {
    SpeechRecognition?: new () => SpeechRecognition;
    webkitSpeechRecognition?: new () => SpeechRecognition;
  }
}
