---
layout: home

hero:
  name: Floyd-Core
  text: 插件开发框架
  tagline: 基于 Spring Framework 6 与 PaperMC，用注解一次性解决命令、权限、配置、国际化、数据库
  image:
    src: /logo.svg
    alt: Floyd-Core
  actions:
    - theme: brand
      text: 快速开始
      link: /guide/installation
    - theme: alt
      text: 项目简介
      link: /guide/introduction
    - theme: alt
      text: GitHub
      link: https://github.com/codeNoob2281/Floyd-Core

features:
  - icon: 🍃
    title: 轻量易学
    details: 没有繁重的启动流程和魔法配置，核心只有十几个类，读一遍源码就能上手。
  - icon: 🌱
    title: 原生 Spring
    details: 直接使用 Spring 容器做依赖注入与 AOP，Service、Component、配置类都能照常使用。
  - icon: ⌨️
    title: 声明式命令
    details: 一个 @SubCommandHandler 加若干 @SubCommandMapping，自动完成注册、权限、参数绑定与 Tab 补全。
  - icon: 🔒
    title: 注解式权限
    details: 用 AspectJ 拦截 @RequiredPermission 标注的方法，自动识别 Player 参数并在失败时发送提示。
  - icon: 🌍
    title: 内置国际化
    details: 基于 ConfigMe 的多语言方案，语言文件放 jar 内或数据目录，按 locale 逐级回退。
  - icon: 🗄️
    title: 数据库与序列化
    details: HikariCP 连接池加轻量 SQL 构建器，支持 PGSQL、MySQL、SQLite；ItemStack 一键 Base64 序列化。
---
