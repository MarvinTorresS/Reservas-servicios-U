package jchat;

/**
 * GESTORSINCRONIZACION - Centraliza todos los mecanismos de sincronización
 *
 * Esta clase es el núcleo de concurrencia del sistema.
 * Todos los locks, semáforos y variables de condición viven aquí,
 * garantizando el orden jerárquico definido en la Fase I:
 *
 *   Nivel 1 → rwlock_calendario   (ReentrantReadWriteLock)
 *   Nivel 2 → sem_capacidad       (Semaphore contador)
 *   Nivel 3 → sem_equipo[]        (Semaphore por tipo)
 *   Nivel 4 → mutex_ttl           (ReentrantLock)
 *   Nivel 5 → mutex_bitacora      (ReentrantLock)
 *
 * REGLA DE ORO: Siempre adquirir en orden 1→5, liberar en orden 5→1
 */

import java.util.concurrent.Semaphore;
import java.util.concurrent.locks.ReentrantLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

public class GestorSincronizacion {

    // ── NIVEL 1: Calendario (RWLock) ───────────────────────────────
    // Permite múltiples lectores simultáneos, escritor exclusivo
    private final ReentrantReadWriteLock rwlockCalendario =
            new ReentrantReadWriteLock(true); // true = fairness

    public ReentrantReadWriteLock.ReadLock  lockLecturaCalendario()  {
        return rwlockCalendario.readLock();
    }
    public ReentrantReadWriteLock.WriteLock lockEscrituraCalendario() {
        return rwlockCalendario.writeLock();
    }

    // ── NIVEL 2: Capacidad máxima (Semáforo contador) ──────────────
    // Inicializado con el aforo máximo del auditorio
    private final Semaphore semCapacidad;

    public Semaphore getSemCapacidad() { return semCapacidad; }

    // ── NIVEL 3: Equipamiento (Semáforos por tipo) ─────────────────
    // Un semáforo por cada tipo de equipo disponible
    private final Semaphore semProyector;
    private final Semaphore semMicrofono;
    private final Semaphore semSonido;

    public Semaphore getSemProyector() { return semProyector; }
    public Semaphore getSemMicrofono() { return semMicrofono; }
    public Semaphore getSemSonido()    { return semSonido;    }

    // ── NIVEL 4: Cola TTL (ReentrantLock) ──────────────────────────
    private final ReentrantLock mutexTTL = new ReentrantLock(true);

    public ReentrantLock getMutexTTL() { return mutexTTL; }

    // ── NIVEL 5: Bitácora (ReentrantLock) ──────────────────────────
    private final ReentrantLock mutexBitacora = new ReentrantLock(true);

    public ReentrantLock getMutexBitacora() { return mutexBitacora; }

    // ── Constructor ────────────────────────────────────────────────
    public GestorSincronizacion(int capacidadMaxima,
                                 int unidadesProyector,
                                 int unidadesMicrofono,
                                 int unidadesSonido) {
        this.semCapacidad  = new Semaphore(capacidadMaxima,  true);
        this.semProyector  = new Semaphore(unidadesProyector, true);
        this.semMicrofono  = new Semaphore(unidadesMicrofono, true);
        this.semSonido     = new Semaphore(unidadesSonido,    true);
    }

    // ── Método de adquisición jerárquica completa ──────────────────
    /**
     * Adquiere todos los recursos necesarios para una reserva
     * siguiendo el orden jerárquico estricto (Nivel 1 → 5).
     * Previene deadlock por espera circular.
     *
     * @param asistentes cantidad de personas a reservar
     * @param equipo tipo de equipo requerido
     * @throws InterruptedException si el hilo es interrumpido
     */
    public void adquirirParaReserva(int asistentes, Reserva.Equipo equipo)
            throws InterruptedException {

        // Nivel 2 — capacidad
        semCapacidad.acquire(asistentes);

        // Nivel 3 — equipamiento según tipo
        try {
            adquirirEquipo(equipo);
        } catch (InterruptedException e) {
            // Si falla el equipo, liberar capacidad ya adquirida
            semCapacidad.release(asistentes);
            throw e;
        }
    }

    /**
     * Libera todos los recursos en orden INVERSO (Nivel 5 → 1).
     */
    public void liberarDeReserva(int asistentes, Reserva.Equipo equipo) {
        // Liberar equipo primero (Nivel 3)
        liberarEquipo(equipo);
        // Liberar capacidad (Nivel 2)
        semCapacidad.release(asistentes);
    }

    // ── Helpers de equipamiento ────────────────────────────────────
        private void adquirirEquipo(Reserva.Equipo equipo)
            throws InterruptedException {
        switch (equipo) {
            case PROYECTOR:
                semProyector.acquire();
                break;
            case MICROFONO:
                semMicrofono.acquire();
                break;
            case SONIDO:
                semSonido.acquire();
                break;
            case COMPLETO:
                semProyector.acquire();
                try {
                    semMicrofono.acquire();
                    try {
                        semSonido.acquire();
                    } catch (InterruptedException e) {
                        semMicrofono.release();
                        throw e;
                    }
                } catch (InterruptedException e) {
                    semProyector.release();
                    throw e;
                }
                break;
            case NINGUNO:
            default:
                break;
        }
    }

    private void liberarEquipo(Reserva.Equipo equipo) {
        switch (equipo) {
            case PROYECTOR:
                semProyector.release();
                break;
            case MICROFONO:
                semMicrofono.release();
                break;
            case SONIDO:
                semSonido.release();
                break;
            case COMPLETO:
                semSonido.release();
                semMicrofono.release();
                semProyector.release();
                break;
            case NINGUNO:
            default:
                break;
        }
    }

    // ── Consulta de disponibilidad (sin locks, solo lectura) ───────
    public int capacidadDisponible() {
        return semCapacidad.availablePermits();
    }

    public int proyectoresDisponibles() { return semProyector.availablePermits(); }
    public int microfonosDisponibles()  { return semMicrofono.availablePermits(); }
    public int sonidosDisponibles()     { return semSonido.availablePermits();    }

    @Override
    public String toString() {
        return String.format(
            "Capacidad: %d | Proyectores: %d | Micrófonos: %d | Sonido: %d",
            capacidadDisponible(),
            proyectoresDisponibles(),
            microfonosDisponibles(),
            sonidosDisponibles()
        );
    }
}