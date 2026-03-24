package jchat;

/**
 * RESERVA - Modelo de una reserva del auditorio
 *
 * Representa una solicitud de uso del auditorio con todos sus atributos.
 * Incluye TTL (Time To Live) para reservas temporales que expiran
 * automáticamente si no son confirmadas en el tiempo establecido.
 *
 * Estados posibles:
 *   TEMPORAL   → Reservada pero pendiente de confirmación (tiene TTL)
 *   CONFIRMADA → Confirmada definitivamente
 *   CANCELADA  → Cancelada por el usuario o expirada por TTL
 */
public class Reserva {

    // ── Estados de la reserva ──────────────────────────────────────
    public enum Estado {
        TEMPORAL, CONFIRMADA, CANCELADA
    }

    // ── Tipos de equipamiento ──────────────────────────────────────
    public enum Equipo {
        NINGUNO, PROYECTOR, MICROFONO, SONIDO, COMPLETO
    }

    // ── Prioridad institucional ────────────────────────────────────
    public enum Prioridad {
        ESTUDIANTE, DOCENTE, DECANATURA
    }

    // ── Atributos ─────────────────────────────────────────────────
    private final String id;           // ID único de la reserva
    private final String solicitante;  // Nombre del usuario
    private final String fecha;        // Formato: DD/MM/YYYY
    private final String hora;         // Formato: HH:MM
    private final int asistentes;      // Cantidad de personas
    private final Equipo equipo;       // Equipamiento solicitado
    private final Prioridad prioridad; // Prioridad del solicitante

    private Estado estado;             // Estado actual
    private long tiempoExpiracion;     // Timestamp de expiración TTL

    // TTL por defecto: 30 segundos para pruebas (en producción sería minutos)
    private static final long TTL_MS = 2 * 60 * 1000;

    // Contador para generar IDs únicos
    private static int contadorId = 1;

    // ── Constructor ───────────────────────────────────────────────
    public Reserva(String solicitante, String fecha, String hora,
                   int asistentes, Equipo equipo, Prioridad prioridad) {
        this.id          = generarId();
        this.solicitante = solicitante;
        this.fecha       = fecha;
        this.hora        = hora;
        this.asistentes  = asistentes;
        this.equipo      = equipo;
        this.prioridad   = prioridad;
        this.estado      = Estado.TEMPORAL;
        this.tiempoExpiracion = System.currentTimeMillis() + TTL_MS;
    }

    // ── Genera ID único sincronizado ──────────────────────────────
    private static synchronized String generarId() {
        return "RSV-" + String.format("%04d", contadorId++);
    }

    // ── Verifica si el TTL expiró ─────────────────────────────────
    public boolean estaExpirada() {
        return estado == Estado.TEMPORAL &&
               System.currentTimeMillis() > tiempoExpiracion;
    }

    // ── Tiempo restante en segundos ───────────────────────────────
    public long segundosRestantes() {
        long restante = (tiempoExpiracion - System.currentTimeMillis()) / 1000;
        return Math.max(0, restante);
    }

    // ── Getters ───────────────────────────────────────────────────
    public String getId()           { return id; }
    public String getSolicitante()  { return solicitante; }
    public String getFecha()        { return fecha; }
    public String getHora()         { return hora; }
    public int getAsistentes()      { return asistentes; }
    public Equipo getEquipo()       { return equipo; }
    public Prioridad getPrioridad() { return prioridad; }
    public Estado getEstado()       { return estado; }
    public long getTiempoExpiracion() { return tiempoExpiracion; }

    // ── Setters de estado ─────────────────────────────────────────
    public synchronized void confirmar() {
        if (estado == Estado.TEMPORAL) {
            estado = Estado.CONFIRMADA;
        }
    }

    public synchronized void cancelar() {
        estado = Estado.CANCELADA;
    }

    public synchronized void expirar() {
        if (estado == Estado.TEMPORAL) {
            estado = Estado.CANCELADA;
        }
    }

    @Override
    public String toString() {
        return String.format("[%s] %s | %s %s | %d personas | %s | %s | TTL: %ds",
                id, solicitante, fecha, hora, asistentes,
                equipo, estado, segundosRestantes());
    }
}