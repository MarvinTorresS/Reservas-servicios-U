package jchat;

/**
 * USUARIO - Modelo de datos de un cliente conectado al auditorio
 *
 * Almacena la referencia al hilo de comunicación (HiloReserva),
 * el ID del cliente y su rol en el sistema.
 */
public class Usuario {

    public enum Rol { CLIENTE, ADMIN }

    private final HiloReserva hilo;
    private final String      idCliente;
    private final Rol         rol;

    // ── Constructor ───────────────────────────────────────────────
    public Usuario(HiloReserva hilo, String idCliente, Rol rol) {
        this.hilo      = hilo;
        this.idCliente = idCliente;
        this.rol       = rol;
    }

    // Constructor simplificado (rol CLIENTE por defecto)
    public Usuario(HiloReserva hilo, String idCliente) {
        this(hilo, idCliente, Rol.CLIENTE);
    }

    // ── Getters ───────────────────────────────────────────────────
    public HiloReserva getHilo()      { return hilo;      }
    public String      getIdCliente() { return idCliente; }
    public Rol         getRol()       { return rol;       }

    // Alias para compatibilidad con código que llame getNombre()
    public String getNombre() { return idCliente; }

    @Override
    public String toString() {
        return "Usuario{id=" + idCliente + ", rol=" + rol + "}";
    }
}