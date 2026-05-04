# Changelog

All notable changes to this project will be documented in this file. See [commit-and-tag-version](https://github.com/absolute-version/commit-and-tag-version) for commit guidelines.

## [2.1.0](https://github.com/Battlegrounds-Development/core/compare/v2.0.7...v2.1.0) (2026-05-04)

## [2.0.7](https://github.com/Battlegrounds-Development/core/compare/v2.0.6...v2.0.7) (2026-03-27)

### [2.0.6](https://github.com/Battlegrounds-Development/core/compare/v2.0.5...v2.0.6) (2026-02-21)

### [2.0.5](https://github.com/Battlegrounds-Development/core/compare/v2.0.4...v2.0.5) (2026-02-21)

### [2.0.4](https://github.com/Battlegrounds-Development/core/compare/v2.0.3...v2.0.4) (2026-02-21)

### [2.0.3](https://github.com/Battlegrounds-Development/core/compare/v2.0.2...v2.0.3) (2026-02-20)


### Bug Fixes

* changed last line to it uses right token key ([ef988c6](https://github.com/Battlegrounds-Development/core/commit/ef988c688456b6ca1634da83fb11e0de9fc53338))

### [2.0.2](https://github.com/Battlegrounds-Development/core/compare/v2.0.1...v2.0.2) (2026-02-20)

### [2.0.1](https://github.com/Battlegrounds-Development/core/compare/v2.0.0...v2.0.1) (2026-02-20)

## 2.0.0 (2026-02-20)


### ⚠ BREAKING CHANGES

* Previous direct access to TaskHelper and EventBus is removed.
Plugins must now interface via BGSApi.tasks() and BGSApi.events().

### Features

* added a BGSColor util to easily add prefixes ([d8a110b](https://github.com/Battlegrounds-Development/core/commit/d8a110b854217f975a69e7824d15765ebb0d2682))
* added a command router so all child plugins can use /bgs <subcommand> ([648bd04](https://github.com/Battlegrounds-Development/core/commit/648bd0424e142947d179a0f32dd7ad734d5d470e))
* added a new service, AbilityService. This will track cooldowns, charges, and ultimates. ([a78465e](https://github.com/Battlegrounds-Development/core/commit/a78465e65469be5015dc23273866b3a724b7b3d3))
* added an attribute service to adjust player attributes in the entire plugin suite ([fddefd9](https://github.com/Battlegrounds-Development/core/commit/fddefd93b4804145ea558fd5f60f2f483f998503))
* added attribute and combat getters to api ([b210a19](https://github.com/Battlegrounds-Development/core/commit/b210a1980d8eb2badc108e82a67627ec5441bb09))
* added combat service which is a merge of damage and defense manager ([fd37f15](https://github.com/Battlegrounds-Development/core/commit/fd37f1511afe47440e55f1b5d35571e9fea0874b))
* added delayed task scheduling ([911f493](https://github.com/Battlegrounds-Development/core/commit/911f4933b7fc5d889e7cd65f07d4d99343600742))
* Added heartbeat service and tick interface to optimize schedulers in extensions. ([a1be031](https://github.com/Battlegrounds-Development/core/commit/a1be031310125899620520870d3c0104c1b6ec9c))
* Added key tickable so we can keep track of tasks. ([f02b06e](https://github.com/Battlegrounds-Development/core/commit/f02b06e75d19cfb5641fb2f01f3e40336a2c1c44))
* added listener registering and subscription in TaskHelper/API ([361e01a](https://github.com/Battlegrounds-Development/core/commit/361e01acabee1e6c407ac7b5d1c7e48b5fa1f369))
* added more listeners that are all relevant to custom armor sets ([0d510bc](https://github.com/Battlegrounds-Development/core/commit/0d510bc971a03ecd49914bae88a27b71e2720317))
* added namespace service accessible in API, and functioning internally ([b57af35](https://github.com/Battlegrounds-Development/core/commit/b57af357c24e93822e6ec6c75838f4dcbec30374))
* added way to remove all attributes from player in attribute services ([e9a0cab](https://github.com/Battlegrounds-Development/core/commit/e9a0cab4b6f828c1a533f95c2d2ae07767c0d98e))
* adjusted core in many ways to support all plugins during implementation ([effbad0](https://github.com/Battlegrounds-Development/core/commit/effbad007c73ad9cb8709a873e7cdc9c14bdde83))
* avoid uuid key collision. Create TaskHelper as gate to add any task. ([df9cfb3](https://github.com/Battlegrounds-Development/core/commit/df9cfb3285e231557fee00aa35d6bdc72463ffca))
* implement naked naming and automated versioning ([14a3af8](https://github.com/Battlegrounds-Development/core/commit/14a3af832eda9ed1d796769ab936f4cb95410285))
* instantiated TaskHelper and updated main for dynamic injection. ([b39358f](https://github.com/Battlegrounds-Development/core/commit/b39358f254a6f9d34f243c0115df0efa71146dec))
* overhaul core architecture with a unified Service-API gateway ([177d554](https://github.com/Battlegrounds-Development/core/commit/177d554674337929dc9ea1d135cee8e8ed4679ec))
* plugin now uses dynamic injection. API classes are registered using bukkit service manager ([d9da4ee](https://github.com/Battlegrounds-Development/core/commit/d9da4ee170092a406e202ddae9c2e9799f8986f9))
* removed direct access to registering tasks. TaskRegistry is the only way now. ([50a3fc8](https://github.com/Battlegrounds-Development/core/commit/50a3fc8de0644ae8e444650c7de9e34f8074a7cf))
* repackaged and updated api to follow package visibility conventions. ([a8325a9](https://github.com/Battlegrounds-Development/core/commit/a8325a981d77b67f4aff6874f79df281dc074bd8))
* task helper now has option to override or not uuid on subscription if explicitly told. ([76c4bfd](https://github.com/Battlegrounds-Development/core/commit/76c4bfdc8de7bfcc5daac8c0748692f61b819fc4))
* updated to 1.21.8 ([4d5067f](https://github.com/Battlegrounds-Development/core/commit/4d5067f27a3df05121bd2ffa2e26dceff6cf2c23))
