# MAKEEEZY Academy Portal

A responsive student and teacher portal for MAKEEEZY Academy.

## Included
- Existing student fee, marks, notice and monthly-test portal (Firebase Firestore sync).
- Daily teaching ideas and official CBSE, NCERT, ePathshala and DIKSHA links.
- Teacher-managed NCERT-style MCQ banks (minimum 25 questions per lesson), phone-number participation log, quiz results and lesson leaderboard.
- Teacher-managed student resource buttons.
- Optional access-code-gated computer learning with sequential lesson completion.
- Progressive Web App manifest, app icon, service worker and GitHub Pages deployment workflow.

## Publishing quizzes
Teacher opens **Daily Quiz Manager**, enables the login tab, and publishes a JSON question bank. Each item must contain `q`, exactly four `options`, and `answer` as an index from 0 to 3. Optional Hindi fields: `hi` and `optionsHi`. At least 25 valid items are required. Publish a revised bank when you want to rotate weekly questions; automatic AI/NCERT question generation is not configured.

## Computer lessons
Teacher opens the quiz manager's Computer Learning Controls, sets an access code, and may edit the ordered lesson list using YouTube embed URLs. Students confirm completion to unlock the next lesson. The app does not verify actual YouTube watch time.

## Deployment
The workflow in `.github/workflows/deploy-pages.yml` deploys the repository root to GitHub Pages on pushes to `main`. Ensure the repository's **Settings → Pages → Build and deployment → Source** is set to **GitHub Actions**. The expected site URL is `https://apploginpm-web.github.io/makeeezy-portal/`.

## Important security note
The current legacy Firebase integration stores app state in a shared Firestore document. Before using this portal with real student phone numbers or sensitive student data, configure Firebase Authentication and restrictive Firestore Security Rules. A phone number is an identifier, not a secure authentication factor.