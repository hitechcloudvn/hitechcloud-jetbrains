# Changelog

All notable changes to this project are documented here. The format follows
[Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project uses
[Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.1.0] - 2026-12-27

### Added

1. HiTechCloud tool window with Account, Services, Domains (nameservers), DNS (zones and records),
   Invoices and Tickets tabs; double-click opens the item on my.hitechcloud.vn.
2. Sign in with a personal token (hbuat_...) or email, password and two-factor code; credentials are
   kept in the IDE password safe, sessions refresh automatically.
3. DNS record add and delete with a confirmation dialog.
4. Call API action for any User API request, with confirmation for requests other than GET.
5. Connect the HiTechCloud customer MCP server (https://mcp.hitechcloud.vn/mcp, OAuth) to JetBrains
   AI Assistant (copy JSON and open settings) or Junie (`.junie/mcp/mcp.json`, project or user).
6. Settings page (environment, custom API URL), English and Vietnamese UI.
7. CI: unit tests, plugin build, IntelliJ Plugin Verifier, secret and public-content scan; release
   workflow that attaches the plugin ZIP.

[Unreleased]: https://github.com/hitechcloudvn/hitechcloud-jetbrains/compare/v0.1.0...HEAD
[0.1.0]: https://github.com/hitechcloudvn/hitechcloud-jetbrains/releases/tag/v0.1.0
