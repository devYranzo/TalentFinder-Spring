
<script setup lang="ts">
import { onMounted } from 'vue'

import SearchBar from '@/components/SearchBar.vue'
import ResultCard from '@/components/ResultCard.vue'

import { useSearch } from '@/composables/useSearch'
import { useMotorStatus } from '@/composables/useMotorStatus'

const { isReady, init } = useMotorStatus()

const {
  query,
  limit,
  results,
  loading,
  copiado,
  error,
  hasSearched,
  canSearch,
  buscar,
  copiarAlPortapapeles,
} = useSearch(isReady)

onMounted(async () => {
  await init()
})
</script>

<template>
  <div
      class="container-fluid d-flex flex-column align-items-center flex-grow-1"
      :class="hasSearched ? 'justify-content-end' : 'justify-content-center'"
  >
    <div class="w-100">
      <ResultCard
          :results="results"
          :copiado="copiado"
          :has-searched="hasSearched"
          :query="query"
          @copiar="copiarAlPortapapeles"
      />

      <div
          v-if="error"
          class="row justify-content-center mb-3"
      >
        <div class="col-lg-7">
          <div
              class="alert alert-danger d-flex align-items-center gap-2 mb-0"
              role="alert"
          >
            <i class="bi bi-exclamation-triangle-fill"></i>
            <span>{{ error }}</span>
          </div>
        </div>
      </div>

      <SearchBar
          v-model="query"
          v-model:limit="limit"
          :is-ready="isReady"
          :loading="loading"
          :can-search="canSearch"
          @buscar="buscar"
      />
    </div>
  </div>
</template>
