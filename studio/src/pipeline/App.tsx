import { useMemo, useState } from "react";
import { alignLastTake } from "../lib/align";
import { assemble } from "../lib/assemble";
import { flywheelScript, scripts } from "../lib/script";
import { analyzeFootage } from "../lib/scenes";
import type { ActivitySpan, EditProject } from "../lib/types";
import { transcribeVoice } from "../lib/whisper";
import { Teleprompter } from "./Teleprompter";
import { Timeline } from "./Timeline";

const saveFile = async (name: string, blob: Blob) => {
  await fetch("/api/save", {
    method: "POST",
    headers: { "x-filename": name },
    body: blob,
  });
};

export const App: React.FC = () => {
  const [scriptId] = useState("flywheel");
  const script = scripts[scriptId] ?? flywheelScript;
  const [screenFile, setScreenFile] = useState<File | null>(null);
  const [screenUrl, setScreenUrl] = useState<string>("");
  const [spans, setSpans] = useState<ActivitySpan[]>([]);
  const [analyzeProgress, setAnalyzeProgress] = useState(0);
  const [analyzing, setAnalyzing] = useState(false);
  const [voiceUrl, setVoiceUrl] = useState("");
  const [status, setStatus] = useState("Drop the flywheel screen recording.");
  const [project, setProject] = useState<EditProject | null>(null);

  const spanLabel = useMemo(() => {
    if (spans.length === 0) {
      return "No analysis yet";
    }
    const seconds = spans.reduce((sum, span) => sum + (span.end - span.start), 0);
    return `${spans.length} active regions, ${seconds.toFixed(0)}s of motion`;
  }, [spans]);

  const onScreen = async (file: File) => {
    setScreenFile(file);
    setScreenUrl(URL.createObjectURL(file));
    setAnalyzing(true);
    setStatus("Scanning frames for motion…");
    try {
      const result = await analyzeFootage(file, setAnalyzeProgress);
      setSpans(result.spans);
      setStatus(`Footage is ${result.duration.toFixed(0)}s. ${result.spans.length} motion cuts.`);
      await saveFile("screen.mp4", file);
    } catch (err) {
      setStatus(err instanceof Error ? err.message : "Analyze failed");
    } finally {
      setAnalyzing(false);
    }
  };

  const onVoice = async (blob: Blob) => {
    const url = URL.createObjectURL(blob);
    setVoiceUrl(url);
    setStatus("Aligning voiceover to the script…");
    try {
      const spoken = await transcribeVoice(blob, setStatus);
      const aligned = alignLastTake(script, spoken);
      const audio = document.createElement("audio");
      audio.src = url;
      await new Promise((resolve) => audio.addEventListener("loadedmetadata", resolve));
      const next = assemble(
        script,
        aligned.sentences,
        spans,
        audio.duration || spoken.at(-1)?.end || 0,
      );
      next.coverage = aligned.coverage;
      setProject(next);
      await saveFile("voice.webm", blob);
      await saveFile(
        "project.json",
        new Blob([JSON.stringify(next, null, 2)], { type: "application/json" }),
      );
      setStatus(
        `Aligned ${(aligned.coverage * 100).toFixed(0)}% of the script. Tweak the timeline, then open Remotion Studio.`,
      );
    } catch (err) {
      setStatus(err instanceof Error ? err.message : "Transcription failed");
    }
  };

  return (
    <div className="app">
      <header>
        <p className="eyebrow">TuningLab</p>
        <h1>Studio</h1>
        <p className="lede">
          Drop raw screen footage, record the flywheel script, and this will cut the picture to your
          voice.
        </p>
      </header>

      <section className="card drop">
        <h2>1. Raw flywheel footage</h2>
        <p className="hint">
          1080p, 30 fps, screen only. You can also copy the file to{" "}
          <code>studio/public/raw/flywheel.mp4</code>.
        </p>
        <input
          type="file"
          accept="video/*"
          onChange={(event) => {
            const file = event.target.files?.[0];
            if (file) {
              void onScreen(file);
            }
          }}
        />
        {analyzing ? (
          <p className="hint warn">Analyzing… {(analyzeProgress * 100).toFixed(0)}%</p>
        ) : (
          <p className="hint">{spanLabel}</p>
        )}
      </section>

      <section>
        <h2>2. Voiceover</h2>
        <Teleprompter script={script} disabled={!screenFile || analyzing} onRecording={onVoice} />
      </section>

      {project && screenUrl ? (
        <section>
          <h2>3. Timeline</h2>
          <Timeline
            project={project}
            screenUrl={screenUrl}
            voiceUrl={voiceUrl}
            onChange={(clips) => setProject({ ...project, clips })}
          />
          <p className="hint">
            Files land in <code>studio/public/media/</code>. Then <code>npm run studio</code> and{" "}
            <code>npm run render</code>.
          </p>
        </section>
      ) : null}

      <p className="status">{status}</p>
    </div>
  );
};
