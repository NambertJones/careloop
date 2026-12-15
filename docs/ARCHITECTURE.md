# How CareLoop is built

What has been tested is listed in the [README](../README.md).

| Part | What it does |
|---|---|
| `mobile/core` | Plain Kotlin with unit tests: dictation rules, medicine list, care plan wording, strip check, teach-back, encryption, and the check on AI output |
| `mobile/app` | Jetpack Compose app for doctor, patient and caregiver |
| `server/` | FastAPI and SQLite. Stores encrypted prescriptions, hands out one-time codes, and serves the pharmacy and nurse pages |

## From speech to prescription

1. Whisper turns speech into text, using a model for the chosen language. Audio over 28 seconds is cut at a quiet moment.
2. `Spoken` turns English words written in Tamil or Hindi script back into English, and spoken numbers into digits.
3. `DictationParser` reads medicines, strength, times, food, days, advice and warning signs by rule.
4. If Gemma is on the phone, it reads the same notes. `Grounding` keeps only what the doctor's words support, and the rules win any conflict.
5. A dose with an unrecognised name becomes its own entry with similar names to choose from. It is never added to another medicine.
6. The doctor edits and approves. Missing name, time or amount blocks approval.

Reminders use exact alarms. A dose not confirmed within an hour counts as missed. A caregiver's phone checks for missed doses about every 15 minutes in the background, the shortest interval Android allows, and every 10 seconds while the plan is open.

## Safety rules

- The model only drafts. Nothing is shared until the doctor approves it.
- Every drug, dose and duration must trace to the doctor's words. Anything missing is left blank and flagged, never guessed. When only a count such as "twice a day" is said, the usual times are filled in for the doctor to check.
- Patient medicine instructions come from fixed Tamil, Hindi and English templates filled with approved fields, not free model text. The Tamil and Hindi still need a fluent reviewer.
- Strip matching and teach-back scoring are rule-based comparisons with the approved prescription. Low OCR confidence says "can't tell, ask your pharmacist".
- Red flags come from what the doctor approved.
- Recording requires a consent screen. Audio is deleted after transcription.
- Demo uses fictional patients only. This is a prototype, not a certified medical device.

## Sharing and privacy

Audio, transcripts and AI processing stay on the phone. Browser links mean the approved prescription itself must leave it, so:

- The phone encrypts the prescription. The key travels in the link's `#fragment`, which browsers do not send to the server.
- The server holds ciphertext, per-item status, expiry, role and an access log.
- The link opens only with a one-time code, limited attempts and an expiry. The doctor passes the code separately; paid SMS is out of scope.
- Dispensed / given events refer to item ids, not drug names.

Accurate claim: "AI runs on the phone; shared prescriptions are end-to-end encrypted", not "data never leaves the phone".
