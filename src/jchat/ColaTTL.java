package jchat;

import java.util.ArrayList;
import java.util.List;

/**
 * COLA TTL - Recurso compartido R4
 *
 * Lista de reservas en estado TEMPORAL con su tiempo de expiración.
 * El HiloTTL la recorre periódicamente para liberar reservas vencidas.
 *
 * Usa mutex_ttl del GestorSincronizacion (Nivel 4).
 * Siempre se adquiere DESPUÉS del calendario (Nivel 1) y equipamiento (Nivel 3).
 */
public class ColaTTL {

    private final GestorSincronizacion gestor;
    private final List<Reserva> cola = new ArrayList<>();

    // ── Constructor ───────────────────────────────────────────────
    public ColaTTL(GestorSincronizacion gestor) {
        this.gestor = gestor;
    }

    // ── Agregar reserva temporal ──────────────────────────────────
    /**
     * Agrega una reserva a la cola de seguimiento TTL.
     * Usa mutex_ttl — exclusión mutua.
     */
    public void agregar(Reserva reserva) {
        gestor.getMutexTTL().lock();
        try {
            cola.add(reserva);
            System.out.println("[TTL] Reserva agregada: " + reserva.getId() +
                " | TTL: " + reserva.segundosRestantes() + "s");
        } finally {
            gestor.getMutexTTL().unlock();
        }
    }

    // ── Eliminar reserva ──────────────────────────────────────────
    /**
     * Elimina una reserva de la cola (confirmada o expirada).
     * Usa mutex_ttl.
     */
    public void eliminar(Reserva reserva) {
        gestor.getMutexTTL().lock();
        try {
            cola.remove(reserva);
        } finally {
            gestor.getMutexTTL().unlock();
        }
    }

    // ── Obtener vencidas (HiloTTL) ────────────────────────────────
    /**
     * Retorna una copia de las reservas cuyo TTL expiró.
     * Usa mutex_ttl — evita RC-5 (expiración vs confirmación).
     */
    public List<Reserva> obtenerVencidas() {
        gestor.getMutexTTL().lock();
        try {
            List<Reserva> vencidas = new ArrayList<>();
            for (Reserva r : cola) {
                if (r.estaExpirada()) {
                    vencidas.add(r);
                }
            }
            return vencidas;
        } finally {
            gestor.getMutexTTL().unlock();
        }
    }

    // ── Buscar por ID ─────────────────────────────────────────────
    /**
     * Busca una reserva por su ID en la cola.
     * Usa mutex_ttl.
     */
    public Reserva buscarPorId(String idReserva) {
        gestor.getMutexTTL().lock();
        try {
            for (Reserva r : cola) {
                if (r.getId().equals(idReserva)) return r;
            }
            return null;
        } finally {
            gestor.getMutexTTL().unlock();
        }
    }

    // ── Consultas de estado ───────────────────────────────────────
    public int size() {
        gestor.getMutexTTL().lock();
        try {
            return cola.size();
        } finally {
            gestor.getMutexTTL().unlock();
        }
    }

    @Override
    public String toString() {
        return "ColaTTL{pendientes=" + size() + "}";
    }
}