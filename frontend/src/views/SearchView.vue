<script setup lang="ts">
import SearchBar from '@/components/SearchBar.vue'
import ResultCard from '@/components/ResultCard.vue'
import { useSearch } from '@/composables/useSearch.ts'

const {
  query,
  lastQuery,
  results,
  discarded,
  searched,
  loading,
  error,
  openingId,
  canSearch,
  buscar,
  abrir,
} = useSearch()
</script>

<template>
  <div
      class="container-fluid d-flex flex-column flex-grow-1 overflow-hidden"
      :class="!searched ? 'justify-content-center' : ''"
  >
    <!-- Resultados -->
    <div
        :class="searched
        ? 'flex-grow-1 overflow-y-auto overflow-x-hidden py-3'
        : 'flex-shrink-0'"
    >
      <div class="w-100">
        <div v-if="error" class="row justify-content-center">
          <div class="col-lg-10">
            <div class="alert alert-danger d-flex align-items-center gap-2" role="alert">
              <i class="bi bi-exclamation-circle" aria-hidden="true"></i>
              <span>{{ error }}</span>
            </div>
          </div>
        </div>
        <ResultCard
            :results="results"
            :query="lastQuery"
            :discarded="discarded"
            :searched="searched"
            :opening-id="openingId"
            @abrir="abrir"
        />
      </div>
    </div>

    <!-- Buscador -->
    <div class="flex-shrink-0 pt-3">
      <SearchBar
          v-model="query"
          :is-ready="true"
          :loading="loading"
          :can-search="canSearch"
          @buscar="buscar"
      />
    </div>

  </div>
</template>
