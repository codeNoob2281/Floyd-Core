import { defineConfig } from 'vitepress'
import { coreVersion, floydVersionVars } from './version'

const repo = 'https://github.com/codeNoob2281/Floyd-Core'

const zhTheme = {
  nav: [
    { text: '指南', link: '/guide/introduction' },
    { text: '模块', link: '/modules/command' },
    { text: '实战', link: '/example/floyd-backpack' },
    { text: '参考', link: '/reference/annotations' }
  ],
  sidebar: {
    '/guide/': [
      {
        text: '指南',
        items: [
          { text: '项目简介', link: '/guide/introduction' },
          { text: '安装与快速开始', link: '/guide/installation' },
          { text: '插件生命周期', link: '/guide/lifecycle' },
          { text: 'Spring 集成', link: '/guide/spring' },
          { text: '配置管理', link: '/guide/configuration' },
          { text: '国际化', link: '/guide/i18n' },
          { text: '日志系统', link: '/guide/logging' },
          { text: '构建与测试', link: '/guide/testing' }
        ]
      }
    ],
    '/modules/': [
      {
        text: '核心模块',
        items: [
          { text: '命令系统', link: '/modules/command' },
          { text: '权限系统', link: '/modules/permission' },
          {
            text: '数据库',
            link: '/modules/database/',
            collapsed: false,
            items: [
              { text: '连接与配置', link: '/modules/database/connection' },
              { text: 'SQL 构建器', link: '/modules/database/sql-builder' },
              { text: 'ORM 映射与读写', link: '/modules/database/orm' },
              { text: '注解配置', link: '/modules/database/annotations' }
            ]
          },
          { text: '物品序列化', link: '/modules/inventory' },
          { text: '工具与类型转换', link: '/modules/common' }
        ]
      }
    ],
    '/example/': [
      {
        text: '实战',
        items: [{ text: 'Floyd-Backpack 剖析', link: '/example/floyd-backpack' }]
      }
    ],
    '/reference/': [
      {
        text: '参考',
        items: [
          { text: '注解速查', link: '/reference/annotations' },
          { text: 'API 索引', link: '/reference/api' }
        ]
      }
    ]
  },
  search: {
    provider: 'local',
    options: {
      translations: {
        button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
        modal: {
          noResultsText: '没有找到相关结果',
          resetButtonTitle: '清除查询条件',
          footer: { selectText: '选择', navigateText: '切换', closeText: '关闭' }
        }
      }
    }
  },
  editLink: { pattern: `${repo}/edit/dev/wiki/:path`, text: '在 GitHub 上编辑此页' },
  docFooter: { prev: '上一篇', next: '下一篇' },
  outline: { label: '本页目录', level: [2, 3] },
  lastUpdated: { text: '最后更新于' },
  darkModeSwitchLabel: '主题',
  sidebarMenuLabel: '目录',
  returnToTopLabel: '回到顶部',
  langMenuLabel: '切换语言',
  footer: {
    message: '基于 GPL-3.0 许可发布',
    copyright: 'Copyright © 2026 floyd'
  }
}

const enTheme = {
  nav: [
    { text: 'Guide', link: '/en/guide/introduction' },
    { text: 'Modules', link: '/en/modules/command' },
    { text: 'In Action', link: '/en/example/floyd-backpack' },
    { text: 'Reference', link: '/en/reference/annotations' }
  ],
  sidebar: {
    '/en/guide/': [
      {
        text: 'Guide',
        items: [
          { text: 'Introduction', link: '/en/guide/introduction' },
          { text: 'Installation', link: '/en/guide/installation' },
          { text: 'Plugin Lifecycle', link: '/en/guide/lifecycle' },
          { text: 'Spring Integration', link: '/en/guide/spring' },
          { text: 'Configuration', link: '/en/guide/configuration' },
          { text: 'Internationalization', link: '/en/guide/i18n' },
          { text: 'Logging', link: '/en/guide/logging' },
          { text: 'Build & Test', link: '/en/guide/testing' }
        ]
      }
    ],
    '/en/modules/': [
      {
        text: 'Core Modules',
        items: [
          { text: 'Command System', link: '/en/modules/command' },
          { text: 'Permission System', link: '/en/modules/permission' },
          {
            text: 'Database',
            link: '/en/modules/database/',
            collapsed: false,
            items: [
              { text: 'Connection and Configuration', link: '/en/modules/database/connection' },
              { text: 'SQL Builders', link: '/en/modules/database/sql-builder' },
              { text: 'ORM Mapping and CRUD', link: '/en/modules/database/orm' },
              { text: 'Annotation Configuration', link: '/en/modules/database/annotations' }
            ]
          },
          { text: 'Item Serialization', link: '/en/modules/inventory' },
          { text: 'Utilities & Type Conversion', link: '/en/modules/common' }
        ]
      }
    ],
    '/en/example/': [
      {
        text: 'In Action',
        items: [{ text: 'Floyd-Backpack Walkthrough', link: '/en/example/floyd-backpack' }]
      }
    ],
    '/en/reference/': [
      {
        text: 'Reference',
        items: [
          { text: 'Annotations', link: '/en/reference/annotations' },
          { text: 'API Index', link: '/en/reference/api' }
        ]
      }
    ]
  },
  search: {
    provider: 'local',
    options: {
      translations: {
        button: { buttonText: 'Search docs', buttonAriaLabel: 'Search docs' },
        modal: {
          noResultsText: 'No results found for',
          resetButtonTitle: 'Reset search',
          footer: { selectText: 'Select', navigateText: 'Navigate', closeText: 'Close' }
        }
      }
    }
  },
  editLink: { pattern: `${repo}/edit/dev/wiki/:path`, text: 'Edit this page on GitHub' },
  docFooter: { prev: 'Previous', next: 'Next' },
  outline: { label: 'On this page', level: [2, 3] },
  lastUpdated: { text: 'Last updated' },
  darkModeSwitchLabel: 'Theme',
  sidebarMenuLabel: 'Menu',
  returnToTopLabel: 'Return to top',
  langMenuLabel: 'Change language',
  footer: {
    message: 'Released under the GPL-3.0 License',
    copyright: 'Copyright © 2026 floyd'
  }
}

export default defineConfig({
  lang: 'zh-CN',
  title: 'Floyd-Core',
  description: '基于 Spring 的 Minecraft 插件开发框架',
  base: process.env.WIKI_BASE ?? '/',
  cleanUrls: true,
  lastUpdated: true,
  // README.md is the contributor guide for this folder, not a site page.
  srcExclude: ['README.md'],
  head: [
    ['link', { rel: 'icon', type: 'image/svg+xml', href: '/logo.svg' }],
    ['meta', { name: 'theme-color', content: '#2f9e6e' }]
  ],
  markdown: {
    lineNumbers: false,
    // Replaces `{{version}}` / `{{versionNumber}}` in every page, code fences
    // included, so versioned snippets cannot drift from the release tag.
    config: floydVersionVars
  },
  vite: {
    define: {
      __FLOYD_CORE_VERSION__: JSON.stringify(coreVersion)
    }
  },
  themeConfig: {
    logo: '/logo.svg',
    socialLinks: [{ icon: 'github', link: repo }],
    // Local search must be declared on the root theme config so VitePress enables
    // the feature flag; per-locale theme configs override the translations.
    search: {
      provider: 'local',
      options: {
        translations: {
          button: { buttonText: '搜索文档', buttonAriaLabel: '搜索文档' },
          modal: {
            noResultsText: '没有找到相关结果',
            resetButtonTitle: '清除查询条件',
            footer: { selectText: '选择', navigateText: '切换', closeText: '关闭' }
          }
        }
      }
    }
  },
  locales: {
    root: {
      label: '简体中文',
      lang: 'zh-CN',
      themeConfig: zhTheme
    },
    en: {
      label: 'English',
      lang: 'en-US',
      link: '/en/',
      themeConfig: enTheme
    }
  }
})
