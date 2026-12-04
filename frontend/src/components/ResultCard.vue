
<script setup lang="ts">
import type { SearchDocument } from '@/types/search'
import filesApi from '@/api/files'

defineProps<{
  results: SearchDocument[]
  copiado: boolean
  hasSearched: boolean
  query: string
}>()

defineEmits<{
  copiar: []
}>()

function formatScore(score: number): string {
  return new Intl.NumberFormat('es-ES', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  }).format(score * 100)
}

async function openDocument(documentId: number, filename: string) {
  try {
    await filesApi.viewFile(documentId, filename)
  } catch (error) {
    console.error('No se pudo abrir el documento:', error)
  }
}
</script>

<template>
  <div v-if="hasSearched" class="row justify-content-center">
    <div class="col-lg-8">

      <!-- AI response -->
      <div class="mb-4">
        <div class="d-flex align-items-center gap-2 mb-2">
          <i class="bi bi-stars text-primary fs-5"></i>
          <span class="fw-semibold">Análisis de búsqueda</span>
        </div>

        <p class="text-body-secondary mb-0">
          Estos son los perfiles encontrados más similares a tu búsqueda de
          <strong class="text-body">{{ query }}</strong>
          que mejor coinciden con lo que buscas.
        </p>
      </div>

      <!-- Results -->
      <div v-if="results.length" class="d-flex flex-column gap-3">
        <article
            v-for="(result, index) in results"
            :key="result.documentId"
            class="glass rounded-4 p-3 p-md-4"
        >
          <!-- Document header -->
          <div
              class="d-flex flex-column flex-md-row
                   justify-content-between align-items-start gap-3 mb-3"
          >
            <div class="d-flex align-items-start gap-3 flex-grow-1 min-w-0">
              <div
                  class="rounded-3 bg-danger bg-opacity-10 text-danger
                     d-flex align-items-center justify-content-center flex-shrink-0"
                  style="width: 46px; height: 46px"
              >
                <i class="bi bi-file-earmark-pdf fs-4"></i>
              </div>

              <div class="flex-grow-1 min-w-0">
                <h5 class="fw-bold mb-1 text-break">
                  {{ result.filename }}
                </h5>
              </div>
            </div>

            <!-- Similarity -->
            <div
                class="rounded-3 bg-success bg-opacity-10
                   text-success px-3 py-2 flex-shrink-0"
            >
              <div class="d-flex align-items-center gap-2">
                <i class="bi bi-bullseye fs-5"></i>

                <div>
                  <div class="fw-bold fs-5 lh-1">
                    {{ formatScore(result.score) }}%
                  </div>

                  <div class="small">
                    Similitud
                  </div>
                </div>
              </div>
            </div>
          </div>

          <button
              type="button"
              class="btn btn-primary btn-sm fw-semibold"
              @click="openDocument(result.documentId, result.filename)"
          >
            <i class="bi bi-box-arrow-up-right me-2"></i>
            Abrir documento
          </button>

          <hr class="opacity-25">

          <!-- Matching snippet -->
          <div>
            <div class="d-flex align-items-center gap-2 mb-2">
              <i class="bi bi-quote fs-5 text-primary"></i>

              <h6 class="fw-bold mb-0">
                Fragmento coincidente
              </h6>
            </div>

            <div class="rounded-3 border p-3">
              <p class="mb-0 text-body-secondary text-break">
                {{ result.snippet }}
              </p>
            </div>
          </div>
        </article>
      </div>

      <!-- Empty results -->
      <div v-else class="text-center py-5">
        <div
            class="rounded-circle bg-body-secondary
               d-inline-flex align-items-center justify-content-center mb-3"
            style="width: 72px; height: 72px"
        >
          <i class="bi bi-search fs-2 text-body-secondary"></i>
        </div>

        <h5 class="fw-bold">
          No se encontraron coincidencias
        </h5>

        <p class="text-body-secondary mb-0">
          No hemos encontrado CVs que coincidan con tu búsqueda.
          Prueba a utilizar otros términos o describir el perfil de otra manera.
        </p>
      </div>
    </div>
  </div>

  <!-- Initial state -->
  <div v-else class="row justify-content-center">
    <div class="col-lg-10">
      <h1 class="text-center">
        ¿Qué perfiles buscas hoy?
      </h1>
    </div>
  </div>
</template>
