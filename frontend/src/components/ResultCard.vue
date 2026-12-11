<script setup lang="ts">
import type { SearchHit } from '@/types/search'

defineProps<{
  results: SearchHit[]
  query: string
  discarded: number
  searched: boolean
  openingId: number | null
}>()

defineEmits<{
  abrir: [hit: SearchHit]
}>()
</script>

<template>
  <!-- Sin búsqueda todavía -->
  <div v-if="!searched" class="row justify-content-center">
    <div class="col-lg-10">
      <h1 class="text-center">¿Qué perfiles buscas hoy?</h1>
    </div>
  </div>

  <!-- Con resultados -->
  <div v-else-if="results.length > 0" class="row justify-content-center">
    <div class="col-lg-10">
      <div class="mb-3 px-1">
        <h2 class="h5 fw-bold mb-1">
          <i class="bi bi-stars text-primary me-2" aria-hidden="true"></i>
          Resultados de búsqueda
        </h2>
        <p class="text-secondary small mb-1">
          {{ results.length }} {{ results.length === 1 ? 'perfil' : 'perfiles' }},
          ordenados de más a menos parecido a
          <strong class="text-white">{{ query }}</strong>.
        </p>
        <p class="text-secondary small mb-0">
          <i class="bi bi-info-circle me-1" aria-hidden="true"></i>
          El orden indica parecido con tu búsqueda, no la idoneidad del candidato.
          La decisión es siempre tuya.
        </p>
      </div>

      <ol class="list-unstyled mb-3">
        <li v-for="(hit, index) in results" :key="hit.documentId" class="mb-3">
          <div class="card glass overflow-hidden">
            <div class="card-body p-4">
              <div class="d-flex align-items-start gap-3">
                <div
                    class="rounded-3 bg-danger-subtle text-danger d-flex align-items-center justify-content-center flex-shrink-0"
                    style="width: 48px; height: 48px"
                    aria-hidden="true"
                >
                  <i class="bi bi-file-earmark-pdf-fill fs-4"></i>
                </div>

                <div class="flex-grow-1 min-w-0">
                  <h3 class="h6 fw-bold mb-1 text-break">{{ hit.filename }}</h3>
                  <button
                      type="button"
                      class="btn btn-primary btn-sm mt-1"
                      :disabled="openingId !== null"
                      @click="$emit('abrir', hit)"
                  >
                    <span
                        v-if="openingId === hit.documentId"
                        class="spinner-border spinner-border-sm me-1"
                        aria-hidden="true"
                    ></span>
                    <i v-else class="bi bi-box-arrow-up-right me-1" aria-hidden="true"></i>
                    Abrir documento
                  </button>
                </div>

                <span
                    class="badge rounded-pill bg-secondary-subtle text-secondary-emphasis flex-shrink-0"
                    :aria-label="'Posición ' + (index + 1)"
                >
                  #{{ index + 1 }}
                </span>
              </div>

              <hr class="my-3 opacity-25"/>

              <p class="small fw-semibold mb-2">
                <i class="bi bi-quote text-primary me-1" aria-hidden="true"></i>
                Fragmento coincidente
                <span class="text-secondary fw-normal">· página {{ hit.page }}</span>
              </p>
              <blockquote class="border rounded-3 p-3 mb-0 small text-secondary">
                {{ hit.snippet }}
              </blockquote>
            </div>
          </div>
        </li>
      </ol>

      <p v-if="discarded > 0" class="text-secondary small text-center mb-4">
        Se {{ discarded === 1 ? 'ha ocultado 1 perfil' : 'han ocultado ' + discarded + ' perfiles' }}
        por parecerse poco a tu búsqueda.
      </p>
    </div>
  </div>

  <!-- Sin resultados -->
  <div v-else class="row justify-content-center">
    <div class="col-lg-10">
      <div class="card glass mb-4">
        <div class="card-body text-center p-5">
          <template v-if="discarded > 0">
            <i class="bi bi-search display-5 text-secondary" aria-hidden="true"></i>
            <h2 class="h5 fw-bold mt-3">Ningún perfil se parece lo suficiente</h2>
            <p class="text-secondary mb-0">
              Hay CVs indexados, pero ninguno se parece lo bastante a
              <strong class="text-white">{{ query }}</strong>.
              Prueba con otras palabras o con una descripción más concreta.
            </p>
          </template>
          <template v-else>
            <i class="bi bi-database-exclamation display-5 text-secondary" aria-hidden="true"></i>
            <h2 class="h5 fw-bold mt-3">No hay CVs indexados todavía</h2>
            <p class="text-secondary mb-0">
              Sube CVs en el Gestor de CVs. Los recién subidos tardan unos segundos en estar disponibles.
            </p>
          </template>
        </div>
      </div>
    </div>
  </div>
</template>