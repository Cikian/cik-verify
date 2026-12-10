<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import type { UsageItem } from '@/api/types'
import { formatDate, formatNumber } from '@/utils/format'

const props = withDefaults(defineProps<{ items: UsageItem[]; height?: number }>(), { height: 260 })

const PADDING = { top: 16, right: 16, bottom: 34, left: 56 }

const wrapper = ref<HTMLElement | null>(null)
const containerWidth = ref(760)
let observer: ResizeObserver | null = null

function compactNumber(value: number): string {
  if (value >= 10000) return `${Math.round(value / 1000)}k`
  if (value >= 1000) return `${(value / 1000).toFixed(1)}k`
  return String(value)
}

function niceScale(rawMax: number, tickCount: number): { max: number; ticks: number[] } {
  const safe = Math.max(1, rawMax)
  const rough = safe / tickCount
  const magnitude = Math.pow(10, Math.floor(Math.log10(rough || 1)))
  const normalized = rough / magnitude
  const step = (normalized <= 1 ? 1 : normalized <= 2 ? 2 : normalized <= 5 ? 5 : 10) * magnitude
  const max = Math.ceil(safe / step) * step
  const ticks: number[] = []
  for (let value = 0; value <= max + step / 2; value += step) ticks.push(Math.round(value))
  return { max, ticks }
}

const totals = computed(() => {
  let challenge = 0
  let verify = 0
  for (const item of props.items) {
    challenge += item.challenge
    verify += item.verify
  }
  return { challenge, verify }
})

const ariaLabel = computed(() => {
  const first = props.items[0]?.date
  const last = props.items[props.items.length - 1]?.date
  if (!first || !last) return '用量柱状图（无数据）'
  return `${formatDate(first)} 至 ${formatDate(last)} 的挑战与校验次数柱状图：挑战合计 ${formatNumber(
    totals.value.challenge,
  )} 次，校验合计 ${formatNumber(totals.value.verify)} 次。详细数值见下方表格。`
})

const chart = computed(() => {
  const items = props.items
  const width = Math.max(560, Math.round(containerWidth.value))
  const plotWidth = width - PADDING.left - PADDING.right
  const plotHeight = props.height - PADDING.top - PADDING.bottom
  const groupWidth = plotWidth / Math.max(1, items.length)
  const rawMax = Math.max(1, ...items.map((item) => Math.max(item.challenge, item.verify)))
  const { max, ticks } = niceScale(rawMax, 4)
  const toY = (value: number) => PADDING.top + plotHeight - (value / max) * plotHeight
  const barWidth = Math.max(3, Math.min(26, groupWidth * 0.3))
  const labelStep = Math.max(1, Math.ceil(items.length / 9))

  const groups = items.map((item, index) => {
    const centerX = PADDING.left + groupWidth * index + groupWidth / 2
    const challengeY = toY(item.challenge)
    const verifyY = toY(item.verify)
    return {
      date: item.date,
      showLabel: index % labelStep === 0 || index === items.length - 1,
      labelX: centerX,
      label: item.date.slice(5).replace('-', '/'),
      challenge: {
        x: centerX - barWidth - 1,
        y: challengeY,
        width: barWidth,
        height: Math.max(0, PADDING.top + plotHeight - challengeY),
        value: item.challenge,
      },
      verify: {
        x: centerX + 1,
        y: verifyY,
        width: barWidth,
        height: Math.max(0, PADDING.top + plotHeight - verifyY),
        value: item.verify,
      },
    }
  })

  return {
    width,
    plotHeight,
    baselineY: PADDING.top + plotHeight,
    gridLines: ticks.map((value) => ({ value, y: toY(value), label: compactNumber(value) })),
    groups,
  }
})

onMounted(() => {
  if (!wrapper.value) return
  observer = new ResizeObserver((entries) => {
    const entry = entries[0]
    if (entry) containerWidth.value = Math.max(560, entry.contentRect.width)
  })
  observer.observe(wrapper.value)
  containerWidth.value = Math.max(560, wrapper.value.clientWidth)
})

onBeforeUnmount(() => {
  observer?.disconnect()
  observer = null
})
</script>

<template>
  <figure ref="wrapper" class="usage-chart">
    <figcaption class="usage-chart__legend">
      <span class="usage-chart__legend-item">
        <span class="usage-chart__swatch usage-chart__swatch--challenge" aria-hidden="true" />
        挑战 challenge
      </span>
      <span class="usage-chart__legend-item">
        <span class="usage-chart__swatch usage-chart__swatch--verify" aria-hidden="true" />
        校验 verify
      </span>
      <span class="usage-chart__totals">
        合计 {{ formatNumber(totals.challenge) }} / {{ formatNumber(totals.verify) }} 次
      </span>
    </figcaption>

    <div class="usage-chart__canvas">
      <svg
        :viewBox="`0 0 ${chart.width} ${height}`"
        :width="chart.width"
        :height="height"
        role="img"
        :aria-label="ariaLabel"
        class="usage-chart__svg"
      >
        <g aria-hidden="true">
          <line
            v-for="line in chart.gridLines"
            :key="`grid-${line.value}`"
            :x1="PADDING.left"
            :x2="chart.width - PADDING.right"
            :y1="line.y"
            :y2="line.y"
            class="usage-chart__grid"
          />
          <text
            v-for="line in chart.gridLines"
            :key="`tick-${line.value}`"
            :x="PADDING.left - 10"
            :y="line.y + 4"
            text-anchor="end"
            class="usage-chart__axis-label"
          >
            {{ line.label }}
          </text>

          <g v-for="group in chart.groups" :key="group.date">
            <rect
              :x="group.challenge.x"
              :y="group.challenge.y"
              :width="group.challenge.width"
              :height="group.challenge.height"
              rx="2"
              class="usage-chart__bar usage-chart__bar--challenge"
            >
              <title>{{ group.date }} · 挑战 {{ formatNumber(group.challenge.value) }} 次</title>
            </rect>
            <rect
              :x="group.verify.x"
              :y="group.verify.y"
              :width="group.verify.width"
              :height="group.verify.height"
              rx="2"
              class="usage-chart__bar usage-chart__bar--verify"
            >
              <title>{{ group.date }} · 校验 {{ formatNumber(group.verify.value) }} 次</title>
            </rect>
            <text
              v-if="group.showLabel"
              :x="group.labelX"
              :y="chart.baselineY + 18"
              text-anchor="middle"
              class="usage-chart__axis-label"
            >
              {{ group.label }}
            </text>
          </g>
        </g>
      </svg>
    </div>
  </figure>
</template>

<style scoped>
.usage-chart {
  margin: 0;
  width: 100%;
}

.usage-chart__legend {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-md);
  margin-bottom: var(--space-sm);
  color: var(--color-text-muted);
  font-size: var(--text-xs);
}

.usage-chart__legend-item {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.usage-chart__swatch {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  flex: none;
}

.usage-chart__swatch--challenge {
  background: var(--chart-challenge);
}

.usage-chart__swatch--verify {
  background: var(--chart-verify);
}

.usage-chart__totals {
  margin-left: auto;
  font-family: var(--font-mono);
  font-variant-numeric: tabular-nums;
}

.usage-chart__canvas {
  width: 100%;
  overflow-x: auto;
  overflow-y: hidden;
}

.usage-chart__svg {
  display: block;
  max-width: 100%;
  height: auto;
}

.usage-chart__grid {
  stroke: var(--chart-grid);
  stroke-width: 1;
  stroke-dasharray: 3 4;
}

.usage-chart__axis-label {
  fill: var(--chart-axis);
  font-size: 11px;
  font-family: var(--font-mono);
}

.usage-chart__bar--challenge {
  fill: var(--chart-challenge);
}

.usage-chart__bar--verify {
  fill: var(--chart-verify);
}
</style>
