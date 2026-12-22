# Milo 0.4.0 compared with Joyride

The baseline is [fundotinc/joyride at a4afc71](https://github.com/fundotinc/joyride/tree/a4afc71f01ec98d5f09ac5f3c7927a62e9ee77b6). This is a source and build comparison. The Android behaviours still need device verification. Milo does **not** provide full Joyride parity.

| Capability | Original Joyride | Milo |
| --- | --- | --- |
| Assistant | ChatGPT login and Skydive access | Quick commands, optional on-device Qwen 0.5B Q4 or reviewed OpenRouter text requests. No ChatGPT login. |
| Speech | Live two-way audio session | Hands-free short commands, a trained wake cue and on-device dictation. No continuous conversational replies. |
| Screen understanding | WebRTC screen video with remote visual reasoning | Local Android labels, window checks and a specialised puzzle reader. No general video feed or general vision assistant. |
| Start and stop | App, Quick Settings, home widget, ten-minute timeout | App, tile, widget, screen-off stop and ten-minute limit. Shortcuts reuse the selected microphone mode with Quick commands. |
| Microphone | Mute or unmute mid-call | Mute voice listening while retaining controls. Start a fresh listening session to re-enable. |
| Tap and drag | Coordinate clicks, press durations, phased drags and cursor movement | Reviewed labelled taps, four swipe directions and single drags between labels. No unrestricted pointer protocol or multi-phase dragging. |
| Point and annotate | Cursor, labels and ink overlays | Short-lived highlight around one visible label, prompts and progress indicators. No freehand ink. |
| Keyboard | Text input, navigation, editing and editor actions | Typing into empty fields, simple left/right/start/end caret motion and backspace. No arbitrary keyboard events, forward delete, tab or submit. |
| Navigation | Back and launcher app drawer | Back, home, scroll, drawer where supported, app catalogue, search and bounded retries. |
| Android support | Android 13+, 32-bit and 64-bit ARM in one APK | Android 13+. Standard build contains ARM64 Qwen. Separate ARM32/64 build omits Qwen. Both include Vosk. Game window capture requires Android 14+. |
| Installation | Upstream release, onboarding and Samsung-specific guidance | Independent debug build, own onboarding. Original signing credentials and upstream release workflow do not carry over. |

## Additional Milo features

- Hands-free mode with optional “Milo” prefix, plus a separate user-trained wake mode and microphone status.
- Launcher search, exact chat lookup, draft protection and fresh send confirmation for supported WhatsApp screens.
- A local Royal Kingdom experiment for ordinary swaps, preference counts and hints. It cannot learn arbitrary apps or games from a demonstration.
- Local and cloud model choices with an explicit outbound preview. The small local model only selects a single listed control.

## Evidence

Upstream [setup and session controls](https://github.com/fundotinc/joyride/blob/a4afc71/README.md), [video benchmark](https://github.com/fundotinc/joyride/blob/a4afc71/docs/benchmark.md) and [Skydive service sources](https://github.com/fundotinc/joyride/tree/a4afc71/kernel/service/src/inc/fun/joyride/skydive) document the reference behaviour. The comparison uses SkydiveForeground, SkydiveEditor, SkydiveGesture, SkydivePeer, SkydiveOverlays and SkydiveVideo. Milo's [Android sources](app/src/main/java/za/ontong/openride) and [tests](app/src/test/java/za/ontong/openride) show the implementation and its limits.

A successful build or signature check does not establish Play Protect approval. Keep Android protections enabled. If a harmful-app warning appears, stop installation and retain the warning for review.
