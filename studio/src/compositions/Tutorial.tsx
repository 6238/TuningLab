import { AbsoluteFill, Html5Audio, Html5Video, Sequence, useVideoConfig } from "remotion";
import type { EditProject } from "../lib/types";

export type TutorialProps = {
  project: EditProject;
  screenSrc: string;
  voiceSrc: string;
};

export const Tutorial: React.FC<TutorialProps> = ({ project, screenSrc, voiceSrc }) => {
  const { fps } = useVideoConfig();

  return (
    <AbsoluteFill style={{ background: "#000" }}>
      {project.clips.map((clip) => {
        const trimBefore = Math.round(clip.srcStart * fps);
        const durationInFrames = Math.max(1, Math.round(clip.duration * fps));
        return (
          <Sequence
            key={clip.id}
            from={Math.round(clip.start * fps)}
            durationInFrames={durationInFrames}
          >
            <AbsoluteFill>
              <Html5Video
                src={screenSrc}
                trimBefore={trimBefore}
                durationInFrames={durationInFrames}
                style={{ width: "100%", height: "100%", objectFit: "contain" }}
              />
            </AbsoluteFill>
          </Sequence>
        );
      })}
      {voiceSrc ? <Html5Audio src={voiceSrc} /> : null}
      <Sequence durationInFrames={Math.round(2.4 * fps)}>
        <AbsoluteFill
          style={{
            pointerEvents: "none",
            justifyContent: "flex-end",
            background: "linear-gradient(transparent, rgba(0,0,0,0.7))",
            padding: 40,
          }}
        >
          <p style={{ color: "white", fontSize: 36, fontWeight: 650, margin: 0 }}>{project.title}</p>
        </AbsoluteFill>
      </Sequence>
    </AbsoluteFill>
  );
};

export const projectDurationInFrames = (project: EditProject) => {
  const last = project.clips[project.clips.length - 1];
  const picture = last ? last.start + last.duration : 0;
  return Math.max(1, Math.round(Math.max(picture, project.voiceDuration) * project.fps));
};
