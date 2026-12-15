# Business case

Prices and targets here are assumptions to test, not results.

**Problem.** A consultation is short, instructions are spoken once, and the printed prescription is hard to read. Wrong timing, stopping early and taking two brands of the same medicine follow from that.

**Who pays.** Small clinics and nursing homes. The doctor saves writing time and sees whether the plan is being followed. It stays free for patients, caregivers, pharmacies and nurses, because each shared link shows CareLoop to a new pharmacy or family.

**Pricing to test.** A free tier with a monthly limit on shared prescriptions, then about ₹499 per doctor per month. Nursing homes pay per site for the nurse view and records.

**Why the cost stays low.** Speech, drafting and strip reading run on the phone, so there is no AI bill per consultation. The server only passes small encrypted messages.

**Why it is hard to copy.**
- It covers the whole loop from doctor to pharmacy to home, not only dictation.
- It handles mixed Tamil, Hindi and English, and asks when a medicine name is unclear.
- It works without internet until the moment of sharing.

**First step.** Five clinics for four weeks, with consent. Measure the time to finish a prescription, edits per draft, teach-back answers right first time, and missed doses.

**Main risks.**

| Risk | What we do |
|---|---|
| A wrong draft | The doctor approves every line. Missing values block or flag. Names are never corrected silently |
| Medical device and telemedicine rules | Get regulatory advice before any real patient uses it |
| Health data law (DPDP Act) | Consent, encryption, expiry and an access log are in the design. Needs legal review |
| Older phones | The rules work without the large model |
