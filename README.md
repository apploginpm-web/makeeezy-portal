# MAKEEEZY Academy Portal

A responsive student and teacher portal for MAKEEEZY Academy.

## Included
- Existing student fee, marks, notice and monthly-test portal (Firebase Firestore sync).
- Daily teaching ideas and official CBSE, NCERT, ePathshala and DIKSHA links.
- Teacher-managed NCERT-style MCQ banks (minimum 25 questions per lesson), phone-number participation log, quiz results and lesson leaderboard.
- Teacher-managed student resource buttons.
- Optional access-code-gated computer learning with sequential lesson completion.
- Progressive Web App manifest, app icon, service worker and GitHub Pages deployment workflow.

## Daily Quiz
Students use the **Daily Quiz** login tab. Maths practice is built in and changes weekly. Teachers add other questions in **Daily Quiz Manager**, one per line: Hindi question | 4 options | correct (1-4) | optional English question | 4 options.

## Computer Course
Teacher opens **Computer Course**, pastes a YouTube playlist link and turns it ON. Students enter their student code; each video unlocks the next.

## Deployment
The workflow in `.github/workflows/deploy-pages.yml` deploys the repository root to GitHub Pages on pushes to `main`. Ensure the repository's **Settings → Pages → Build and deployment → Source** is set to **GitHub Actions**. The expected site URL is `https://apploginpm-web.github.io/makeeezy-portal/`.

## Important security note
The current legacy Firebase integration stores app state in a shared Firestore document. Before using this portal with real student phone numbers or sensitive student data, configure Firebase Authentication and restrictive Firestore Security Rules. A phone number is an identifier, not a secure authentication factor.