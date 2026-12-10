<script setup lang="ts">
import { computed } from 'vue'
import {
  Cpu,
  Layers,
  MousePointerClick,
  Puzzle,
  RotateCw,
  ShieldCheck,
  type LucideIcon,
} from 'lucide-vue-next'

const props = withDefaults(defineProps<{ type: string; size?: number }>(), { size: 20 })

const ICONS: Record<string, LucideIcon> = {
  SLIDER: Puzzle,
  ROTATE: RotateCw,
  CONCAT: Layers,
  WORD_IMAGE_CLICK: MousePointerClick,
  POW: Cpu,
}

const icon = computed<LucideIcon>(() => ICONS[props.type] ?? ShieldCheck)
</script>

<template>
  <component :is="icon" :size="size" aria-hidden="true" />
</template>
