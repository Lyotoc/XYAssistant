<script setup lang="ts">
import { computed } from 'vue'
import { websiteIconAssets, type WebsiteIconName } from './websiteIconAssets'

const props = withDefaults(defineProps<{
  name: WebsiteIconName
  label?: string
}>(), {
  label: ''
})

const asset = computed(() => websiteIconAssets[props.name])
</script>

<template>
  <img
    class="website-icon"
    :src="asset.base"
    :srcset="`${asset.base} 1x, ${asset.retina} 2x`"
    :alt="label"
    :aria-hidden="label ? undefined : 'true'"
    draggable="false"
  >
</template>

<style scoped>
.website-icon {
  display: block;
  width: 1em;
  height: 1em;
  max-width: none;
  object-fit: contain;
  user-select: none;
}
</style>
