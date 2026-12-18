import type { ActivitySpan, EditProject, ScreenClip, TutorialScript } from "./types";
import type { SentenceTiming } from "./align";

export const assemble = (
  script: TutorialScript,
  timings: SentenceTiming[],
  spans: ActivitySpan[],
  voiceDuration: number,
): EditProject => {
  const bySentence = new Map(timings.map((t) => [t.sentence.id, t]));
  const clips: ScreenClip[] = [];
  let clipIndex = 0;
  const id = () => `clip-${++clipIndex}`;
  let timeline = 0;
  let spanIndex = 0;
  let spanUsed = 0;

  const take = (seconds: number, chapterId: string) => {
    let need = Math.max(0.4, seconds);
    while (need > 0.05 && spanIndex < spans.length) {
      const span = spans[spanIndex];
      const available = span.end - span.start - spanUsed;
      if (available <= 0.05) {
        spanIndex += 1;
        spanUsed = 0;
        continue;
      }
      const use = Math.min(available, need);
      clips.push({
        id: id(),
        start: timeline,
        duration: use,
        srcStart: span.start + spanUsed,
        chapterId,
      });
      timeline += use;
      spanUsed += use;
      need -= use;
    }
    if (need > 0.05 && clips.length > 0) {
      clips[clips.length - 1].duration += need;
      timeline += need;
    }
  };

  script.chapters.forEach((chapter) => {
    const hits = chapter.sentences
      .map((sentence) => bySentence.get(sentence.id))
      .filter((row): row is SentenceTiming => Boolean(row));
    const start = hits[0]?.start ?? timeline;
    const end = hits[hits.length - 1]?.end ?? start + 4;
    take(Math.max(1.2, end - start), chapter.id);
  });

  const matched = timings.filter((t) => t.matched > 0).length;

  return {
    title: script.title,
    fps: 30,
    width: 1920,
    height: 1080,
    screenName: "screen.mp4",
    voiceName: "voice.webm",
    clips,
    voiceDuration,
    coverage: matched / Math.max(1, timings.length),
  };
};
