
<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import indexingApi, { type IndexingStatus } from '@/api/indexing'
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()

const status = ref<IndexingStatus | null>(null)

const isLoading = ref(false)
const isReindexing = ref(false)
const errorMessage = ref('')
const successMessage = ref('')

const isAdmin = computed(() => authStore.profile?.role === 'ADMIN')

const totalCVs = computed(() => {
  if (!status.value) return 0

  return (
      status.value.pending +
      status.value.indexing +
      status.value.indexed +
      status.value.failed
  )
})

const indexedPercentage = computed(() => {
  if (!totalCVs.value || !status.value) return 0

  return Math.round((status.value.indexed / totalCVs.value) * 100)
})

async function loadStatus() {
  isLoading.value = true
  errorMessage.value = ''

  try {
    status.value = await indexingApi.getStatus()
  } catch {
    errorMessage.value = 'No se ha podido obtener el estado de indexación.'
  } finally {
    isLoading.value = false
  }
}

async function reindexAll() {
  const confirmed = window.confirm(
      '¿Estás seguro de que quieres reindexar todos los CVs de tu organización?',
  )

  if (!confirmed) return

  isReindexing.value = true
  errorMessage.value = ''
  successMessage.value = ''

  try {
    await indexingApi.reindexAll()

    successMessage.value =
        'La solicitud de reindexación se ha enviado correctamente.'

    await loadStatus()
  } catch {
    errorMessage.value =
        'No se ha podido iniciar la reindexación. Inténtalo de nuevo.'
  } finally {
    isReindexing.value = false
  }
}

onMounted(() => {
  if (isAdmin.value) {
    loadStatus()
  }
})
</script>

<template>
  <div class="container-fluid p-3 p-md-4 d-flex flex-column min-vh-100">
    <!-- Header -->
    <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
      <div>
        <h1 class="h3 fw-bold mb-1">
          <i class="bi bi-database me-2"></i>
          Indexación
        </h1>
        <p class="text-secondary small mb-0">
          Supervisa y gestiona la indexación de los CVs de tu organización.
        </p>
      </div>
    </div>

    <!-- Permission -->
    <div v-if="!isAdmin" class="glass rounded-4 p-5 text-center">
      <i class="bi bi-shield-lock fs-1 text-body-secondary"></i>
      <h5 class="fw-bold mt-3">Acceso restringido</h5>
      <p class="text-body-secondary mb-0">
        Solo los administradores de la organización pueden consultar y gestionar
        la indexación.
      </p>
    </div>

    <template v-else>
      <!-- Error -->
      <div
          v-if="errorMessage"
          class="alert alert-danger d-flex align-items-center gap-2"
          role="alert"
      >
        <i class="bi bi-exclamation-triangle"></i>
        <span>{{ errorMessage }}</span>
      </div>

      <!-- Success -->
      <div
          v-if="successMessage"
          class="alert alert-success d-flex align-items-center gap-2"
          role="alert"
      >
        <i class="bi bi-check-circle"></i>
        <span>{{ successMessage }}</span>
      </div>

      <!-- Loading -->
      <div v-if="isLoading && !status" class="glass rounded-4 p-5 text-center">
        <div class="spinner-border text-primary mb-3" role="status"></div>
        <p class="text-body-secondary mb-0">
          Cargando información de indexación...
        </p>
      </div>

      <template v-else-if="status">
        <!-- Summary -->
        <div class="row g-3 mb-4">
          <div class="col-12 col-md-3">
            <div class="glass rounded-4 p-3 h-100">
              <div class="d-flex justify-content-between align-items-start">
                <div>
                  <p class="text-body-secondary small fw-semibold mb-2">CVs Pendientes</p>
                  <h3 class="fw-bold mb-0">{{ status.pending }}</h3>
                </div>
                <div class="bg-primary-subtle text-secondary rounded-3 p-3">
                  <i class="bi bi-clock-history fs-4"></i>
                </div>
              </div>
            </div>
          </div>

          <div class="col-12 col-md-3">
            <div class="glass rounded-4 p-3 h-100">
              <div class="d-flex justify-content-between align-items-start">
                <div>
                  <p class="text-body-secondary small fw-semibold mb-2">CVs En proceso</p>
                  <h3 class="fw-bold mb-0">{{ status.indexing }}</h3>
                </div>
                <div class="bg-primary-subtle text-info rounded-3 p-3">
                  <i class="bi bi-arrow-repeat fs-4"></i>
                </div>
              </div>
            </div>
          </div>

          <div class="col-12 col-md-3">
            <div class="glass rounded-4 p-3 h-100">
              <div class="d-flex justify-content-between align-items-start">
                <div>
                  <p class="text-body-secondary small fw-semibold mb-2">CVs Indexados</p>
                  <h3 class="fw-bold mb-0">{{ status.indexed }}</h3>
                </div>
                <div class="bg-primary-subtle text-success rounded-3 p-3">
                  <i class="bi bi-check-circle fs-4"></i>
                </div>
              </div>
            </div>
          </div>

          <div class="col-12 col-md-3">
            <div class="glass rounded-4 p-3 h-100">
              <div class="d-flex justify-content-between align-items-start">
                <div>
                  <p class="text-body-secondary small fw-semibold mb-2">CVs Fallidos</p>
                  <h3 class="fw-bold mb-0">{{ status.failed }}</h3>
                </div>
                <div class="bg-primary-subtle text-danger rounded-3 p-3">
                  <i class="bi bi-exclamation-circle fs-4"></i>
                </div>
              </div>
            </div>
          </div>
        </div>

        <!-- Progress -->
        <div class="mb-4">
          <div class="d-flex flex-wrap justify-content-between align-items-center gap-2 mb-3">
            <div>
              <h5 class="fw-bold mb-1">Progreso de indexación</h5>
              <p class="text-body-secondary small mb-0">
                Resumen del estado de todos los CVs de la organización.
              </p>
            </div>

            <span class="fw-bold fs-4">{{ indexedPercentage }}%</span>
          </div>

          <div
              class="progress mb-3"
              role="progressbar"
              :aria-valuenow="indexedPercentage"
              aria-valuemin="0"
              aria-valuemax="100"
              style="height: 12px"
          >
            <div
                class="progress-bar bg-success"
                :style="{ width: `${indexedPercentage}%` }"
            ></div>
          </div>

          <div class="d-flex flex-wrap justify-content-between gap-2 small">
            <span class="text-body-secondary">
              {{ status.indexed }} de {{ totalCVs }} CVs indexados
            </span>
            <span class="text-body-secondary">
              {{ totalCVs }} CVs en total
            </span>
          </div>
          <div class="d-flex align-items-center mt-2">
            <button
                type="button"
                class="btn glass gap-2 p-2"
                :disabled="isReindexing || isLoading"
                @click="reindexAll"
            >
                <span
                    v-if="isReindexing"
                    class="spinner-border spinner-border-sm"
                    role="status"
                ></span>
              <i v-else class="bi bi-arrow-repeat"></i>
              {{ isReindexing ? 'Iniciando...' : 'Reindexar todos los CVs' }}
            </button>
          </div>
        </div>
      </template>

      <!-- Initial load error / empty state -->
      <div
          v-else-if="!isLoading"
          class="glass rounded-4 p-5 text-center"
      >
        <i class="bi bi-database-exclamation fs-1 text-body-secondary"></i>
        <h5 class="fw-bold mt-3">Información no disponible</h5>
        <p class="text-body-secondary mb-3">
          No se ha podido cargar el estado de indexación.
        </p>
        <button
            type="button"
            class="btn btn-primary"
            @click="loadStatus"
        >
          <i class="bi bi-arrow-clockwise me-2"></i>
          Reintentar
        </button>
      </div>
    </template>
  </div>
</template>
