# elicitsurvey.com

elicitsurvey.com is a Firebase Hosting site (`elicit-survey`, in the Firebase project `elicit-survey`).
It serves one product page, `public/index.html`: what Elicit Survey does, how to try it, and the
downloads. The page is static and loads nothing from another site.

The download links and the version under **Downloads** name the release `docker-compose.yml`
defaults to. Change them when that default changes, as in the umbrella's `README.md`; CI does not
check them here. `images/author-designer.png` is Author's manual figure `12-section-opened.png`.

`style.css` is elicitsoftware.com's stylesheet, copied unchanged from `public/style.css` of the
`ElicitSoftware` site's repository; copy it again when that one changes. Rules only this page needs
go in `survey.css`.

    cd website
    firebase deploy --only hosting
