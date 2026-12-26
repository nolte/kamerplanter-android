# kamerplanter-android

![Kami holds a USB microscope to a leaf while the phone shows the mite and uploads the photo](.github/assets/kamerplanter-android-banner.svg)

Native Android companion app for [kamerplanter](https://github.com/nolte/kamerplanter) — capture pest photos with a USB (UVC) microscope and feed them into the plant-care pipeline.

[![CI](https://github.com/nolte/kamerplanter-android/actions/workflows/ci.yml/badge.svg?branch=develop)](https://github.com/nolte/kamerplanter-android/actions/workflows/ci.yml)

## Purpose

Phone-camera macro shots are rarely sharp enough to tell spider mites, thrips, aphids or scale apart. This app connects a cheap USB (UVC) microscope over USB-C/OTG, shows a live preview, grabs a still frame as JPEG, and hands it to kamerplanter's upload / pest-identification flow — without touching the phone's WiFi connection. External UVC cameras are not reachable from web or cross-platform camera APIs, which is why this app is native Kotlin ([ADR 0001](docs/en/adrs/0001-tech-stack.md), [issue #1](https://github.com/nolte/kamerplanter-android/issues/1)).

## Usage

```bash
task setup    # one-time: git hooks + docs virtualenv
task lint     # detekt (incl. ktlint rules) + Android Lint
task test     # JVM unit tests
task check    # aggregated quality gate
task assemble # release APK
```

Building requires a JDK 21 and the Android SDK (`local.properties` → `sdk.dir`) — or open the repository in the VS Code dev container (`.devcontainer/`), which ships both and runs `task setup` on first start; it needs a Linux host with KVM ([details](.devcontainer/README.md)). Releases ship as signed APKs via GitHub Releases.

## Structure

| Path | Contents |
| --- | --- |
| `app/` | Application module — entry point, navigation, theming |
| `core/connection/` | Which instance the app talks to and with which credential, plus the two stores that persist it |
| `core/network/` | kamerplanter API client (OpenAPI-generated, Retrofit) |
| `feature/microscope/` | UVC capture feature; the engine stays isolated behind `MicroscopeCamera` |
| `feature/settings/` | Connecting to an instance — QR pairing and the connection state machine |
| `docs/` | MkDocs documentation, incl. architecture decision records |
| `spec/` | Requirements and domain knowledge |

The Gradle multi-module layout (`app/`, `core/`, `feature/` at the root) is the documented Android-conventional deviation from the portfolio's `src/<component>/` rule — see `CLAUDE.md`.

## Kamerplanter ecosystem

Kamerplanter spans several repositories. Each tile links to its project.

<!-- kamerplanter-ecosystem:start -->
| | Project |
|---|---|
| <a href="https://github.com/nolte/kamerplanter"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-tile.svg" width="96" height="96" alt="Kamerplanter"></a> | **[kamerplanter](https://github.com/nolte/kamerplanter)**<br>The plant lifecycle management system itself: plan, grow, care for and harvest plants, from seed to harvest. |
| <a href="https://github.com/nolte/kamerplanter-ha"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-ha-tile.svg" width="96" height="96" alt="Kamerplanter Home Assistant"></a> | **[kamerplanter-ha](https://github.com/nolte/kamerplanter-ha)**<br>Custom integration that brings plants, tanks and care tasks from Kamerplanter into Home Assistant. |
| <a href="https://github.com/nolte/kamerplanter-android"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-android-tile.svg" width="96" height="96" alt="Kamerplanter Android"></a> | **[kamerplanter-android](https://github.com/nolte/kamerplanter-android)**<br>Native Android companion app: capture pest photos with a USB/UVC microscope and upload them to Kamerplanter. |
| <a href="https://github.com/nolte/kamerplanter-goose"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-goose-tile.svg" width="96" height="96" alt="Kamerplanter Goose"></a> | **[kamerplanter-goose](https://github.com/nolte/kamerplanter-goose)**<br>Shareable Goose recipes that wire the Kamerplanter and Home Assistant MCP servers into repeatable plant-care runs. |
| <a href="https://github.com/nolte/kamerplanter-appliance"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-appliance-tile.svg" width="96" height="96" alt="Kamerplanter Appliance"></a> | **[kamerplanter-appliance](https://github.com/nolte/kamerplanter-appliance)**<br>Bootable, self-updating appliance that runs Kamerplanter on Proxmox VE, hosted servers and mini PCs. |
| <a href="https://github.com/nolte/kamerplanter-infrastructure"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-infrastructure-tile.svg" width="96" height="96" alt="Kamerplanter Infrastructure"></a> | **[kamerplanter-infrastructure](https://github.com/nolte/kamerplanter-infrastructure)**<br>Terraform modules and scripts that deploy the Kamerplanter appliance on Proxmox VE and hosting providers. |
| <a href="https://github.com/nolte/kamerplanter-artwork"><img src="https://raw.githubusercontent.com/nolte/kamerplanter-artwork/develop/exports/banner/kamerplanter-artwork-tile.svg" width="96" height="96" alt="Kamerplanter Artwork"></a> | **[kamerplanter-artwork](https://github.com/nolte/kamerplanter-artwork)**<br>Kami, the mascot: character reference, illustrations, icons and the banners of all Kamerplanter repositories. |
<!-- kamerplanter-ecosystem:end -->

## Related repositories

- [nolte/kamerplanter](https://github.com/nolte/kamerplanter) — the plant lifecycle management system this app talks to
- [nolte/kamerplanter-ha](https://github.com/nolte/kamerplanter-ha) — Home Assistant integration
- [nolte/gh-plumbing](https://github.com/nolte/gh-plumbing) — shared CI/CD workflows and repo configuration

## Status

Usable against a self-hosted instance, and not yet released. The tech stack is decided
([ADR 0001](docs/en/adrs/0001-tech-stack.md)); what works today:

- **Connect** to your own instance by pairing code, API key or light mode, with the credential
  under an Android Keystore key and the connection manageable from Settings.
- **Your plants** as a filterable list — search, location, species, phase, "needs attention",
  and removed plants on request — and a page per plant with its master data, phase, care,
  photos, diary and past pest checks.
- **Pest detection** from the phone camera or a USB (UVC) microscope: the instance recognises,
  the app renders the findings over the frame, tells a beneficial from a pest, says when the
  recogniser abstained, and takes your verdict back to the instance.
- **A diary** per plant, with photos from either camera, editable and paged.
- **Add a plant** by hand from the instance's species catalogue, or from a photo the instance
  identifies — consent first, candidates ranked with their confidence, the form pre-filled and
  fully editable, nothing created until it is confirmed, and the photo kept as the plant's cover.

Not verified end to end on hardware yet: the microscope capture against the reference device
(issue #1) and the device-level criteria of issues #9, #10 and #12.

## License

[MIT](LICENSE)
