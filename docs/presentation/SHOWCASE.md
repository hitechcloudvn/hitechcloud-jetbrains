<p align="center"><img src="images/banner-en.png" alt="HiTechCloud for JetBrains IDEs"></p>

# HiTechCloud for JetBrains IDEs: showcase

**English** · [Tiếng Việt](SHOWCASE.vi.md) · [Back to README](../../README.md)

See services, domains, DNS, invoices and tickets without leaving the IDE.

Download: [PowerPoint](hitechcloud-jetbrains-en.pptx) · [PDF](hitechcloud-jetbrains-en.pdf)

## Fewer browser tabs

| Before | With this project |
| --- | --- |
| Open the portal to check an expiry date | A tab in the IDE lists services and domains |
| Test an API call with a separate client | Call API opens the JSON response in the editor |
| Write mcp.json for Junie by hand | A menu action adds the server and keeps the others |

## What the plugin does

<img src="images/features-en.png" alt="Tool window; DNS editing; Call API; MCP for AI tools; Password safe; Two languages">

## From ZIP to your account

<img src="images/flow-en.png" alt="Download → Install → Sign in → Browse">

## How the code is organised

| Part | What it does |
| --- | --- |
| api/ | User API client with retries, session refresh and 2FA |
| mcp/ | Builds the MCP configuration for AI Assistant and Junie |
| ui/, actions/ | Tool window, dialogs and menu actions |
| settings/, service/ | Environment choice, credentials and shared services |

## Install in four steps

1. Download the ZIP and do not unzip it
2. Install it from Settings, Plugins, gear icon
3. Create a token with only the scopes you need
4. Open the HiTechCloud window and sign in

```bash
# install: Settings > Plugins > Install Plugin from Disk
#   hitechcloud-jetbrains-<version>.zip

# build from source, JDK 21
./gradlew check
./gradlew buildPlugin
./gradlew verifyPlugin
./gradlew runIde
```

## Good to know

- **Not on JetBrains Marketplace yet.** GitHub Releases is the official source for now
- **2024.3 or newer.** The verifier runs against 2024.3, 2025.3 and 2026.3
- **Domains are read-only.** Nameservers can be viewed and copied, not changed

## Deck preview

[<img src="images/deck-en.png" alt="Deck preview">](hitechcloud-jetbrains-en.pdf)
