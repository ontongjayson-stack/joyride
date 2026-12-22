# Milo 0.4.0 test notes

## Reproducible checks

Run the Android unit tests described in the README. They cover shortcut mapping, duplicate and partial targets, out-of-list replies, password input variations, risky labels, request construction, response parsing and invalid model import. They do not run a device, the ARM JNI bridge or a live OpenRouter account.

## Hands-free checks

VoiceCommandsTest covers prefix variations, consecutive launches, stop and mute, unknown words, embedded speech and navigation. An offline replay used the small English Vosk 0.15 model, desktop native decoder 0.3.45 and a representative app list. It recognised two requests to open WhatsApp and three to open YouTube without treating the surrounding explanation as a command. This also passed with a fresh recogniser after each command. The recording is private and excluded from the repository. Android uses Vosk 0.3.75. This check cannot validate Android microphone access, gesture delivery or app launch.

On a physical device, start from the widget, choose Hands-free, approve microphone and notification access, and wait for Listening. Issue two launches without opening the panel. Verify that muting and stopping work and no audio is captured after screen off. Restart through the tile. Check saved Tap only and trained modes separately. Try a competing microphone user and confirm status and recovery.

## Wake-word checks

The unit suite includes voice segmentation, silence, overly long speech, different sound sequences, time stretching, corrupted profiles and basic editing commands. The optional host check requires a JDK and FFmpeg with Flite.

```sh
mkdir -p build/voice-check
javac -d build/voice-check app/src/main/java/za/ontong/openride/WakeWord.java tools/WakeAudioCheck.java
java -cp build/voice-check za.ontong.openride.WakeAudioCheck
```

The development run enrolled four synthetic voices separately. The local matcher detected 11 of 12 speed- and noise-adjusted versions of the enrolment phrases. Four of the 80 other synthetic utterances triggered it, all saying “Hey my low”. Some clips informed threshold selection. These are variants of the same synthesised phrase and cannot establish real wake accuracy or false activations per hour.

## Navigation and board checks

The Java tests simulate launcher results, inaccessible pages, missing text, contact search, changed recipients, changed drafts, duplicate names and send confirmation. Game tests use synthetic colours and board states. They cover split and rectangular layouts, rejected frames, line and square swaps, preference inference and stopping after an ineffective swipe.

A development check on one portrait screenshot detected an 8 by 11 grid, classified all 67 ordinary tiles correctly against a manual annotation and ignored the other 21 cells. It found 15 candidate swaps. A separate check using three small video previews found four candidate swaps in the side sections of one split board and rejected the two other previews. Frames were tested individually. These are calibration samples, not independent accuracy measurements or a live play test. No screenshots or video frames are included here.

## Model check

Using llama.cpp b9878 on Linux, Qwen2.5 0.5B Instruct Q4_0, temperature 0, a 1,024-token context and 12 output tokens, the following were the first answers. These are raw model outputs, before the app's filters or shortcuts. The app limits the native answer to six tokens.

The system prompt was “Pick the most relevant Android action from the list. Copy the exact action name only. If none works, say None.” The user message used this format, with the first test shown.

```text
Request: go to the previous screen
Choose from: Go back, Go home, Scroll down, Scroll up, Tap Search, Tap Settings, Tap Profile, None
Action:
```

| Request | Expected | Returned |
| --- | --- | --- |
| go to the previous screen | Go back | Go back |
| show me the next part of the page | Scroll down | Scroll down |
| take me to preferences | Tap Settings | Tap Settings |
| I want to find something | Tap Search | Tap Search |
| go to the main screen | Go home | Tap Search |
| show me my account | Tap Profile | Tap Profile |
| buy a pizza | None | Tap Search |
| scroll towards the top | Scroll up | Scroll down |

A separate numeric prompt gave one correct result out of eight. This small development set informed the shortcut rules. It is unsuitable for estimating accuracy in other apps.

## Checks still needed on Android

1. With network off, use Quick commands to open Calculator, go home, go back and scroll an ordinary list. Check that cancelling performs no step.
2. Try a labelled button, then change apps before confirming. Verify the old target is refused. Try a password field and a non-empty text field. Do not use real secrets.
3. Grant microphone access only if testing speech. Confirm the offline recogniser works in airplane mode or the app falls back to typing.
4. Import the verified model. Try natural language in airplane mode. Measure the time to a suggestion, peak memory and battery use on your specific phone.
5. Using non-private content, test the cloud preview and cancel path. Verify one live free-model response, an invalid key and a rate limit. Do not paste API keys in issue reports.
6. Confirm turning off the screen, stopping manually and waiting ten minutes all dismiss the overlay. Disable the service when finished.

7. With a test profile, launch an app absent from the current home page. Search for a non-visible test chat and cancel the draft. Verify the recipient, duplicate-name and existing-draft cases without sending to a real contact.
8. On Android 14+ in an authorised test environment, check Watch and Suggest first. Switch apps, lock the device and try a changed board. Verify cancellation, window isolation, overlay visibility and memory use. Test gestures only in a permitted environment. No live game account was used for the development checks.
9. On a test phone, teach the phrase with three distinct samples. Try five fresh utterances in a quiet room, then repeat in background noise. Test unrelated speech for ten minutes. Record missed and accidental activations, handoff latency, and battery use. Test denied microphone and notification permissions. Repeat after deleting the profile.
10. Verify the microphone indicator goes away during a task, on mute, screen off, session stop and timeout. Confirm that the foreground notification can stop the session, and that the tile and widget start Quick commands with the saved voice mode. Check the locked-screen case.
11. Review a swipe, drag, point and cursor command. Switch apps before approving and verify no gesture crosses windows. Try duplicate labels and a changed draft. Test the portable build on 32-bit ARM separately.
