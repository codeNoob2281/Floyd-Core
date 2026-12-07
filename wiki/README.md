# Floyd-Core 文档站 / Documentation Site

基于 [VitePress](https://vitepress.dev/) 的双语文档站（简体中文 + English），源码在 `wiki/`，与 Maven 项目互不干扰。

Bilingual documentation site built with VitePress (Simplified Chinese + English). The site lives in `wiki/` and is independent of the Maven build.

## 本地开发 / Development

```bash
cd wiki
pnpm install
pnpm dev          # http://localhost:5173
```

Node.js 18+ 即可；仓库使用 `pnpm`（`pnpm-workspace.yaml` 里已放行 `esbuild` 的安装脚本）。

Node.js 18+ is enough. The repo uses `pnpm`; `pnpm-workspace.yaml` already allows the `esbuild` install script.

## 构建与预览 / Build & Preview

```bash
pnpm build        # 产物在 .vitepress/dist
pnpm preview      # 本地预览构建产物
```

构建时会检查内部链接，出现 dead link 会直接报错，请先修好再提交。

The build validates internal links; dead links fail the build.

## 部署 / Deployment

### 自动部署到 GitHub Pages

`.github/workflows/wiki-pages.yml` 在 **`main` 分支有推送时**自动构建并发布（也支持手动 `workflow_dispatch`）：

```
push(main) → pnpm install → pnpm build → upload-pages-artifact → deploy-pages
```

- `base` 不需要手写：工作流用 `actions/configure-pages` 的输出 `base_path` 注入 `WIKI_BASE`（项目页为 `/<repo>/`，`<user>.github.io` 仓库为 `/`）。
- 首次使用需在仓库 **Settings → Pages → Build and deployment → Source** 选择 **GitHub Actions**，否则 `configure-pages` 会报 Pages 未启用。
- 部署地址：`https://<owner>.github.io/Floyd-Core/`。

`.github/workflows/wiki-pages.yml` builds and publishes on every push to **`main`** (and on manual dispatch). `base` is derived from `actions/configure-pages`'s `base_path`, so nothing needs to be hardcoded. Set **Settings → Pages → Source** to **GitHub Actions** once before the first run.

### 手动构建 / 其他托管

```bash
pnpm build        # 产物在 .vitepress/dist
```

- **GitHub Pages（手动）**：构建时显式指定 `base`，否则资源路径会 404。

  ```bash
  WIKI_BASE=/Floyd-Core/ pnpm build
  ```

  Windows PowerShell：

  ```powershell
  $env:WIKI_BASE='/Floyd-Core/'; pnpm build
  ```

- **Nginx / OSS / Cloudflare Pages**：`base` 保持默认 `/`，把 `.vitepress/dist` 整个目录上传即可。

`cleanUrls: true` 已开启，访问路径不带 `.html` 后缀。GitHub Pages 默认支持把 `/foo` 映射到 `/foo.html`，无需额外配置；若用 Nginx，请确认 `try_files` 回退到对应的 `$uri.html` 或目录 `index.html`。

`cleanUrls: true` is enabled, so URLs have no `.html` suffix. GitHub Pages maps `/foo` to `/foo.html` by default, so no extra configuration is needed there. On Nginx make sure `try_files` falls back to `$uri.html` or the directory `index.html`.

## 目录结构 / Layout

```
wiki/
├── .vitepress/
│   ├── config.mts          # 站点配置：i18n、导航、侧边栏、搜索、版本号注入
│   └── theme/              # 默认主题 + 品牌色 + 版本标签
├── public/                 # 静态资源（logo）
├── index.md                # 中文首页
├── guide/                  # 中文指南
├── modules/                # 中文模块文档
├── example/                # 中文实战
├── reference/              # 中文参考
└── en/                     # 英文站（结构与中文一一对应）
```

新增页面时，中文放 `wiki/<section>/x.md`，英文放 `wiki/en/<section>/x.md`，并在 `.vitepress/config.mts` 的 `zhTheme.sidebar` / `enTheme.sidebar` 中登记链接。

When adding a page, put the Chinese file at `wiki/<section>/x.md` and the English one at `wiki/en/<section>/x.md`, then register both in `zhTheme.sidebar` / `enTheme.sidebar` inside `.vitepress/config.mts`.

## 版本标签 / Version Badge

左上角 logo 旁的 `vX.Y.Z` 标签由 `.vitepress/theme/VersionBadge.vue` 渲染，通过 `nav-bar-title-after` 插槽挂在导航栏标题后面。

版本号在构建时从**仓库根目录 `pom.xml`** 的 `floyd-core` 坐标读取（`config.mts` 里的 `readCoreVersion()`），再经 `vite.define` 注入为 `__FLOYD_CORE_VERSION__`，因此：

- 升级版本只需改 `pom.xml`，文档站自动跟随，不会出现"文档写着旧版本"；
- 单独拷贝 `wiki/` 目录构建时读不到 POM，会显示 `vunknown`；
- 标签点击跳转 GitHub Releases；`< 420px` 宽度的移动端自动隐藏。

The badge next to the logo is rendered by `.vitepress/theme/VersionBadge.vue` and mounted through the `nav-bar-title-after` slot.

Its text comes from the `floyd-core` version in the repository root `pom.xml` at build time (`readCoreVersion()` in `config.mts`), injected as `__FLOYD_CORE_VERSION__` via `vite.define`. So bumping `pom.xml` updates the site automatically; building `wiki/` in isolation shows `vunknown`; the badge links to GitHub Releases and hides below 420px.

## 配置注意点 / Config Gotchas

VitePress 1.x 的两个坑，改动 `config.mts` 时务必留意：

1. **本地化主题配置必须放在顶层 `locales[lang].themeConfig`**，放到 `themeConfig.locales` 里不会生效（那里只影响语言选择器的标签）。
2. **`search.provider: 'local'` 必须写在根 `themeConfig` 上**，否则功能开关不会打开，搜索框渲染为空；语言差异只覆盖 `search.options.translations`。

Two VitePress 1.x gotchas when editing `config.mts`:

1. Locale theme config must live under the top-level `locales[lang].themeConfig`; putting it in `themeConfig.locales` has no effect.
2. `search.provider: 'local'` must be declared on the root `themeConfig`, otherwise the feature flag stays off and the search box renders empty; locales should only override `search.options.translations`.
