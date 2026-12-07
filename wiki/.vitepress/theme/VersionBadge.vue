<script setup lang="ts">
import { computed } from 'vue'
import { useData } from 'vitepress'

const version = __FLOYD_CORE_VERSION__
const { lang } = useData()

const title = computed(() =>
  lang.value.startsWith('zh') ? `当前版本 v${version}` : `Current version v${version}`
)
</script>

<template>
  <a
    class="version-tag"
    href="https://github.com/codeNoob2281/Floyd-Core/releases"
    target="_blank"
    rel="noreferrer"
    :title="title"
  >
    v{{ version }}
  </a>
</template>
