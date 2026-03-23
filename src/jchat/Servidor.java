package jchat;

import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;

public class Servidor {

    // ── Recursos compartidos del sistema (R1 → R5) ──
    public static final Calendario calendario = new Calendario();
    public static final RecursoAuditorio recursos = new RecursoAuditorio(200); // aforo máximo
    public static final ColaTTL colaTTL = new ColaTTL();
    public static final Bitacora bitacora = new Bitacora();

    // Lista de clientes conectados
    public static final List<HiloReserva> clientesConectados =
        Collections.synchronizedList(new ArrayList<>());

    public static void main(String[] args) {
        try (ServerSocket serverSocket = new ServerSocket(8000)) {
            System.out.println("[SERVIDOR] Auditorio en línea - Puerto 8000");

            // Arrancar hilo de expiración TTL (demonio)
            HiloTTL hiloTTL = new HiloTTL(calendario, recursos, colaTTL, bitacora);
            hiloTTL.setDaemon(true);
            hiloTTL.start();

            // Mostrar interfaz del servidor
            FrmServidor ventana = new FrmServidor();
            ventana.setVisible(true);

            // Ciclo de aceptación de clientes
            while (true) {
                Socket clienteSocket = serverSocket.accept();
                DataInputStream entrada = new DataInputStream(
                    new BufferedInputStream(clienteSocket.getInputStream()));
                String idCliente = entrada.readUTF(); // primer mensaje = identificación

                System.out.println("[SERVIDOR] Cliente conectado: " + idCliente);

                // Un hilo por cliente — patrón del jchat conservado
                HiloReserva hilo = new HiloReserva(
                    clienteSocket, idCliente,
                    calendario, recursos, colaTTL, bitacora
                );
                clientesConectados.add(hilo);
                hilo.start();
            }

        } catch (IOException e) {
            System.out.println("[ERROR] Servidor: " + e.getMessage());
        }
    }
}