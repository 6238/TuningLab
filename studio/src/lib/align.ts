import { allSentences } from "./script";
import type { ScriptSentence, SpokenWord, TutorialScript } from "./types";

const norm = (word: string) =>
  word.toLowerCase().replace(/[^a-z0-9]/g, "");

const same = (a: string, b: string) => {
  const x = norm(a);
  const y = norm(b);
  return x.length > 0 && x === y;
};

export type SentenceTiming = {
  sentence: ScriptSentence;
  start: number;
  end: number;
  matched: number;
};

/**
 * Walk the transcript backward so a full second take wins over a fumbled first try.
 */
export const alignLastTake = (
  script: TutorialScript,
  spoken: SpokenWord[],
): { sentences: SentenceTiming[]; coverage: number } => {
  const sentences = allSentences(script);
  const scriptWords = sentences.flatMap((sentence, sentenceIndex) =>
    sentence.words.map((word, wordIndex) => ({ word, sentenceIndex, wordIndex })),
  );

  const assigned: Array<SpokenWord | null> = Array(scriptWords.length).fill(null);
  let si = scriptWords.length - 1;

  for (let wi = spoken.length - 1; wi >= 0 && si >= 0; wi--) {
    if (same(spoken[wi].word, scriptWords[si].word)) {
      assigned[si] = spoken[wi];
      si -= 1;
      continue;
    }
    if (si > 0 && same(spoken[wi].word, scriptWords[si - 1].word)) {
      assigned[si - 1] = spoken[wi];
      si -= 2;
    }
  }

  const timings: SentenceTiming[] = sentences.map((sentence, sentenceIndex) => {
    const hits = scriptWords
      .map((item, i) => ({ item, spoken: assigned[i] }))
      .filter((row) => row.item.sentenceIndex === sentenceIndex && row.spoken);

    if (hits.length === 0) {
      return { sentence, start: -1, end: -1, matched: 0 };
    }

    return {
      sentence,
      start: Math.min(...hits.map((h) => h.spoken!.start)),
      end: Math.max(...hits.map((h) => h.spoken!.end)),
      matched: hits.length / sentence.words.length,
    };
  });

  let cursor = 0;
  for (let i = 0; i < timings.length; i++) {
    if (timings[i].start >= 0) {
      cursor = timings[i].end;
      continue;
    }
    const next = timings.slice(i + 1).find((t) => t.start >= 0);
    const guessed = 60 / 150 * sentences[i].words.length;
    timings[i] = {
      ...timings[i],
      start: cursor,
      end: next ? Math.min(next.start, cursor + guessed) : cursor + guessed,
    };
    cursor = timings[i].end;
  }

  const matchedWords = assigned.filter(Boolean).length;
  return { sentences: timings, coverage: matchedWords / Math.max(1, scriptWords.length) };
};
