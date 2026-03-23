package jchat;

public class Reserva {

    public enum Estado { LIBRE, RESERVADO_TEMPORAL, CONFIRMADO, CANCELADO }

    private final String idReserva;
    private final String idCliente;
    private final String fecha;
    private final String horaInicio;
    private final String horaFin;
    private final int cantAsistentes;
    private final String tipoEquipo;
    private volatile Estado estado;
    private final long ttlExpiracion; // timestamp de expiración

    public Reserva(String idCliente, String fecha, String horaInicio,
                   String horaFin, int asistentes, String equipo) {
        this.idReserva    = java.util.UUID.randomUUID().toString().substring(0, 8);
        this.idCliente    = idCliente;
        this.fecha        = fecha;
        this.horaInicio   = horaInicio;
        this.horaFin      = horaFin;
        this.cantAsistentes = asistentes;
        this.tipoEquipo   = equipo;
        this.estado       = Estado.RESERVADO_TEMPORAL;
        this.ttlExpiracion = System.currentTimeMillis() + 30_000; // 30 segundos TTL
    }

    public boolean estaVencida() {
        return System.currentTimeMillis() > ttlExpiracion;
    }

    // Getters
    public String getIdReserva()   { return idReserva; }
    public String getIdCliente()   { return idCliente; }
    public String getFecha()       { return fecha; }
    public String getHoraInicio()  { return horaInicio; }
    public String getHoraFin()     { return horaFin; }
    public int getCantAsistentes() { return cantAsistentes; }
    public String getTipoEquipo()  { return tipoEquipo; }
    public Estado getEstado()      { return estado; }
    public void setEstado(Estado e){ this.estado = e; }
    public long getTTL()           { return ttlExpiracion; }
}