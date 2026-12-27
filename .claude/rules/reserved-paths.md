---
paths:
  - "checkReservedPaths.sh"
  - "Survey/src/main/resources/db/**/V027*"
  - "Survey/src/main/resources/db/**/V028*"
  - "Admin/**/SurveyDefinitionFileFields*.java"
  - "Author/**/UrlPaths*.java"
  - "Author-*/**/UrlPaths*.java"
---

# Reserved first segments of a survey path

The reserved first segments are in three places that must agree: Survey's `V027` and `V028` (a
migration that has run cannot be edited, so a segment reserved later gets a new one), Admin's
`SurveyDefinitionFileFields` and Author's `UrlPaths`.

- `checkReservedPaths.sh` — the first segments no survey path may take (umbrella #261) are one
  list: Survey's `V027` and `V028` together, on both migration tracks, Admin's `SurveyDefinitionFileFields` and
  Author's `UrlPaths` name the same set, and every page Survey routes at a fixed segment
  (`/section`, `/report` and so on) is in it. The segments Survey serves without a Vaadin route
  (`/api`, `/brand`, `/q`, `/VAADIN`, the static folders) are not read from the source. Run by
  `buildDockerImages.sh` after `checkLicense.sh`.

