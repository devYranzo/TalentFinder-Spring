<script setup lang="ts">
import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'

const authStore = useAuthStore()

const profile = computed(() => authStore.profile)

const fullName = computed(() => {
  const firstName = profile.value?.firstName ?? ''
  const lastName = profile.value?.lastName ?? ''

  return `${firstName} ${lastName}`.trim() || 'Usuario'
})

const initials = computed(() => {
  const firstName = profile.value?.firstName ?? ''
  const lastName = profile.value?.lastName ?? ''

  const firstInitial = firstName.charAt(0)
  const lastInitial = lastName.charAt(0)

  return `${firstInitial}${lastInitial}`.toUpperCase() || 'U'
})

const roleLabel = computed(() => {
  switch (profile.value?.role) {
    case 'ADMIN':
      return 'Administrador'
    case 'RECRUITER':
      return 'Reclutador'
    default:
      return 'Usuario'
  }
})
</script>

<template>
  <div class="container-fluid p-3 p-md-4 d-flex flex-column min-vh-100">
    <!-- Page header -->
    <div class="d-flex flex-wrap justify-content-between align-items-center gap-3 mb-4">
      <div>
        <h1 class="h3 fw-bold mb-1">
          <i class="bi bi-person-circle me-2"></i>
          Mi perfil
        </h1>
        <p class="text-secondary small mb-0">
          Consulta la información de tu cuenta.
        </p>
      </div>
    </div>

    <div v-if="profile" class="row g-4">
      <!-- Profile summary -->
      <div class="col-12">
        <div class="glass rounded-4 p-4">
          <div class="d-flex flex-column flex-sm-row align-items-center gap-4">
            <div
                class="rounded-circle bg-primary bg-opacity-10 text-primary
                     d-flex align-items-center justify-content-center
                     fw-bold fs-2 flex-shrink-0"
                style="width: 96px; height: 96px"
            >
              {{ initials }}
            </div>

            <div class="text-center text-sm-start">
              <h3 class="fw-bold mb-1">{{ fullName }}</h3>

              <div class="d-flex flex-wrap justify-content-center justify-content-sm-start gap-2">
                <span class="badge rounded-pill bg-primary bg-opacity-10 text-light px-3 py-2">
                  {{ roleLabel }}
                </span>
              </div>
            </div>
          </div>
        </div>
      </div>

      <!-- Personal information -->
      <div class="col-12 col-lg-7">
        <div class="glass rounded-4 p-4 h-100">
          <div class="d-flex align-items-center gap-2 mb-4">
            <i class="bi bi-person-vcard fs-4 text-primary"></i>
            <h5 class="fw-bold mb-0">Información personal</h5>
          </div>

          <div class="row g-4">
            <div class="col-12 col-md-6">
              <label class="form-label text-body-secondary small">
                Nombre
              </label>
              <p class="fw-semibold mb-0">
                {{ profile.firstName || 'No disponible' }}
              </p>
            </div>

            <div class="col-12 col-md-6">
              <label class="form-label text-body-secondary small">
                Apellidos
              </label>
              <p class="fw-semibold mb-0">
                {{ profile.lastName || 'No disponibles' }}
              </p>
            </div>

            <div class="col-12">
              <label class="form-label text-body-secondary small">
                Correo electrónico
              </label>
              <p class="fw-semibold mb-0 text-break">
                {{ profile.email }}
              </p>
            </div>
          </div>
        </div>
      </div>

      <!-- Account security -->
      <div class="col-12 col-lg-5">
        <div class="glass rounded-4 p-4 h-100">
          <div class="d-flex align-items-center gap-3">
            <div
                class="rounded-3 bg-primary bg-opacity-10 text-primary
                     d-flex align-items-center justify-content-center flex-shrink-0"
                style="width: 48px; height: 48px"
            >
              <i class="bi bi-lock fs-4"></i>
            </div>

            <div class="flex-grow-1">
              <h5 class="fw-bold mb-1">Seguridad</h5>
              <p class="text-body-secondary mb-0">
                Los permisos de tu cuenta son gestionados por el administrador.
              </p>
            </div>
          </div>
        </div>
      </div>
    </div>

    <!-- No profile -->
    <div v-else class="glass rounded-4 p-5 text-center">
      <i class="bi bi-person-exclamation fs-1 text-body-secondary"></i>
      <h5 class="fw-bold mt-3">No se ha podido cargar el perfil</h5>
      <p class="text-body-secondary mb-0">
        No hay información de usuario disponible.
      </p>
    </div>
  </div>
</template>
