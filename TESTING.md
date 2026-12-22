# OpenRide 0.2.0 test notes

## Reproducible checks

Run the Android unit tests described in the README. They cover shortcut mapping, duplicate and partial targets, out-of-list replies, password input variations, risky labels, request construction, response parsing and invalid model import. They do not run a device, the ARM JNI bridge or a live OpenRouter account.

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
