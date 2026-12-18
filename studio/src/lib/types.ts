export type ScriptSentence = {
  id: string;
  text: string;
  words: string[];
};

export type ScriptChapter = {
  id: string;
  title: string;
  cue: string;
  sentences: ScriptSentence[];
};

export type TutorialScript = {
  id: string;
  title: string;
  chapters: ScriptChapter[];
};

export type SpokenWord = {
  word: string;
  start: number;
  end: number;
};

export type ActivitySpan = {
  start: number;
  end: number;
  meanMad: number;
};

export type ScreenClip = {
  id: string;
  /** Seconds on the finished timeline. */
  start: number;
  duration: number;
  /** Seconds into the raw screen recording. */
  srcStart: number;
  chapterId: string;
};

export type EditProject = {
  title: string;
  fps: number;
  width: number;
  height: number;
  screenName: string;
  voiceName: string;
  clips: ScreenClip[];
  voiceDuration: number;
  coverage: number;
};
