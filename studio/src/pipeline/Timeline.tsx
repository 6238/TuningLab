import { Player } from "@remotion/player";
import { Tutorial, projectDurationInFrames } from "../compositions/Tutorial";
import type { EditProject, ScreenClip } from "../lib/types";

type Props = {
  project: EditProject;
  screenUrl: string;
  voiceUrl: string;
  onChange: (clips: ScreenClip[]) => void;
};

const PX = 48;

export const Timeline: React.FC<Props> = ({ project, screenUrl, voiceUrl, onChange }) => {
  const duration = Math.max(project.voiceDuration, project.clips.at(-1)?.start ?? 0) + 1;

  const onTrim = (id: string, delta: number, edge: "start" | "end") => {
    onChange(
      project.clips.map((clip) => {
        if (clip.id !== id) {
          return clip;
        }
        if (edge === "start") {
          const shift = Math.min(clip.duration - 0.2, Math.max(-clip.srcStart, delta));
          return {
            ...clip,
            srcStart: clip.srcStart + shift,
            duration: clip.duration - shift,
            start: clip.start + shift,
          };
        }
        return { ...clip, duration: Math.max(0.2, clip.duration + delta) };
      }),
    );
  };

  return (
    <div className="stack">
      <div className="preview">
        <Player
          component={Tutorial}
          inputProps={{ project, screenSrc: screenUrl, voiceSrc: voiceUrl }}
          durationInFrames={projectDurationInFrames(project)}
          fps={project.fps}
          compositionWidth={project.width}
          compositionHeight={project.height}
          style={{ width: "100%", aspectRatio: "16 / 9" }}
          controls
        />
      </div>
      <div className="clips">
        <p className="track-label">Screen</p>
        <div className="track" style={{ width: duration * PX }}>
          {project.clips.map((clip) => (
            <div
              key={clip.id}
              className="clip"
              style={{ left: clip.start * PX, width: Math.max(8, clip.duration * PX) }}
            >
              <button type="button" onClick={() => onTrim(clip.id, -0.2, "start")}>
                [
              </button>
              <span style={{ flex: 1, overflow: "hidden", padding: "0 6px" }}>{clip.chapterId}</span>
              <button type="button" onClick={() => onTrim(clip.id, 0.2, "end")}>
                ]
              </button>
            </div>
          ))}
        </div>
        <p className="track-label">Voice</p>
        <div className="track" style={{ width: duration * PX, height: 40 }}>
          <div className="voice-bar" style={{ width: project.voiceDuration * PX }} />
        </div>
      </div>
    </div>
  );
};
