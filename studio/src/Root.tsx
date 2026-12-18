import "./index.css";
import { Composition, staticFile } from "remotion";
import { Tutorial, projectDurationInFrames } from "./compositions/Tutorial";
import type { EditProject } from "./lib/types";

const fallbackProject: EditProject = {
  title: "Tuning a flywheel in TuningLab",
  fps: 30,
  width: 1920,
  height: 1080,
  screenName: "screen.mp4",
  voiceName: "voice.webm",
  clips: [{ id: "placeholder", start: 0, duration: 2, srcStart: 0, chapterId: "goal" }],
  voiceDuration: 2,
  coverage: 0,
};

export const RemotionRoot: React.FC = () => {
  const project = fallbackProject;

  return (
    <Composition
      id="Tutorial"
      component={Tutorial}
      durationInFrames={projectDurationInFrames(project)}
      fps={project.fps}
      width={project.width}
      height={project.height}
      defaultProps={{
        project,
        screenSrc: staticFile("media/screen.mp4"),
        voiceSrc: staticFile("media/voice.webm"),
      }}
      calculateMetadata={async () => {
        try {
          const response = await fetch(staticFile("media/project.json"));
          const loaded = (await response.json()) as EditProject;
          return {
            durationInFrames: projectDurationInFrames(loaded),
            fps: loaded.fps,
            width: loaded.width,
            height: loaded.height,
            props: {
              project: loaded,
              screenSrc: staticFile(`media/${loaded.screenName}`),
              voiceSrc: staticFile(`media/${loaded.voiceName}`),
            },
          };
        } catch {
          return {};
        }
      }}
    />
  );
};
