---
layout: home

hero:
  name: Floyd-Core
  text: Plugin Framework
  tagline: Built on Spring Framework 6 and PaperMC — commands, permissions, config, i18n and database, all annotation-driven
  image:
    src: /logo.svg
    alt: Floyd-Core
  actions:
    - theme: brand
      text: Get Started
      link: /en/guide/installation
    - theme: alt
      text: Introduction
      link: /en/guide/introduction
    - theme: alt
      text: GitHub
      link: https://github.com/codeNoob2281/Floyd-Core

features:
  - icon: 🍃
    title: Small and Readable
    details: No heavy bootstrap or hidden magic — a dozen core classes you can read in one sitting.
  - icon: 🌱
    title: Plain Spring
    details: Dependency injection and AOP come from a standard Spring container. Services, components and config classes work as usual.
  - icon: ⌨️
    title: Declarative Commands
    details: One @SubCommandHandler plus a few @SubCommandMapping methods, and registration, permissions, parameter binding and tab completion are done.
  - icon: 🔒
    title: Annotation Permissions
    details: AspectJ intercepts methods annotated with @RequiredPermission, detects the Player argument and sends a message on failure.
  - icon: 🌍
    title: Built-in i18n
    details: ConfigMe-backed locale files shipped in the jar or placed in the data folder, with a locale fallback chain.
  - icon: 🗄️
    title: Database & Serialization
    details: HikariCP pool with a lightweight SQL builder for PostgreSQL, MySQL and SQLite, plus Base64 ItemStack serialization.
---
