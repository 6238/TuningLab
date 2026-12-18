# TuningLab Studio

Record the screen once. Record the voiceover against a teleprompter. This app cuts them together with Remotion.

The engine is [Remotion](https://www.remotion.dev) (TypeScript). `npm run studio` is Remotion Studio — full timeline, captions, split, export. This pipeline feeds it.

## While you record the flywheel

1. **1080p 30fps**, Sim GUI + Phoenix Tuner only. **No mic** on this pass.
2. Go through the whole flywheel process. Pauses and fumbles are fine. Do not edit.
3. Save the file as:

`C:\Users\ryan\Dev\TuningLab\studio\public\raw\flywheel.mp4`

or drop it on the web UI.

## Run the pipeline

```bash
cd studio
npm run dev
```

Open http://localhost:5173

1. Drop the screen recording. It scans frames for motion and drops dead air.
2. Click **Record voiceover**. Read the scrolling word. Chrome/Edge will highlight as you speak. Say a sentence twice if you flub; the **last** take is kept.
3. Whisper (local WebGPU) timestamps the audio and lays the motion clips under your voice.
4. Trim on the built-in timeline, then:

```bash
npm run studio    # Remotion editor, all the usual tools
npm run render    # out/flywheel.mp4
```

Use a browser with **WebGPU** (Chrome or Edge) for transcription.

## Layout

| Path | What |
| --- | --- |
| `src/pipeline` | Teleprompter + auto-cut UI |
| `src/lib/scenes.ts` | Frame-difference motion detect |
| `src/lib/align.ts` | Script vs Whisper, last take wins |
| `src/compositions/Tutorial.tsx` | Remotion composition |
| `public/raw` | Drop raw OBS files |
| `public/media` | `screen.mp4`, `voice.webm`, `project.json` after a run |
