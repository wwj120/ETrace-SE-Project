<script setup lang="ts">
withDefaults(
  defineProps<{
    size?: 'small' | 'large'
    light?: boolean
  }>(),
  { size: 'small', light: false },
)
</script>

<template>
  <div class="brand-lockup" :class="[size, { light }]">
    <span class="brand-symbol" aria-hidden="true">
      <svg viewBox="0 0 48 48" fill="none">
        <path d="M10 30.5C16.5 23 21 24.5 29 17.5C33 14 36.5 12.5 39 12.5" stroke="currentColor" stroke-width="3.2" stroke-linecap="round" />
        <path d="M10 36.5C18 29 27 30.5 39 18.5" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" opacity=".42" />
        <circle cx="10.5" cy="30.7" r="3.1" fill="currentColor" />
        <circle cx="29" cy="18" r="3.1" fill="currentColor" />
        <circle cx="39" cy="12.5" r="3.1" fill="currentColor" />
        <path d="M14 13.5h7.2M14 8.5h12" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" />
      </svg>
    </span>
    <span class="brand-copy">
      <span class="brand-name">ETrace</span>
      <span class="brand-sub">电子废弃物全链路溯源</span>
    </span>
  </div>
</template>

<style scoped>
.brand-lockup {
  display: flex;
  align-items: center;
  gap: 11px;
  color: var(--et-green-950);
  line-height: 1;
}

.brand-symbol {
  display: grid;
  width: 40px;
  height: 40px;
  place-items: center;
  border-radius: 13px;
  color: #fff;
  background: linear-gradient(145deg, #128b80, #07554f);
  box-shadow: 0 8px 18px rgba(15, 118, 110, 0.2);
}

.brand-symbol svg {
  width: 30px;
  height: 30px;
}

.brand-copy {
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.brand-name {
  font-size: 21px;
  font-weight: 800;
  letter-spacing: -0.04em;
}

.brand-sub {
  color: var(--et-muted);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.06em;
  white-space: nowrap;
}

.brand-lockup.light {
  color: #fff;
}

.brand-lockup.light .brand-sub {
  color: rgba(255, 255, 255, 0.58);
}

.brand-lockup.light .brand-symbol {
  background: rgba(255, 255, 255, 0.14);
  box-shadow: none;
}

.brand-lockup.large .brand-symbol {
  width: 52px;
  height: 52px;
  border-radius: 16px;
}

.brand-lockup.large .brand-symbol svg {
  width: 38px;
  height: 38px;
}

.brand-lockup.large .brand-name {
  font-size: 28px;
}

.brand-lockup.large .brand-sub {
  font-size: 12px;
}
</style>
