package edu.icesi.smartgrid.ami.distribuida.gateway;

import static org.junit.jupiter.api.Assertions.*;

import com.zeroc.Ice.Communicator;
import com.zeroc.Ice.Current;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.contratos.*;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/** El Proxy del gateway con replicas reales por Ice en el mismo proceso. */
class ServicioGatewayAmiTest {

    private static final class WorkerFalso implements IRecepcionDatagramas {
        final AtomicInteger atendidos = new AtomicInteger();
        volatile boolean lleno;

        @Override
        public CompletionStage<Acuse> recibirAsync(Datagrama d, Current actual) throws CapacidadAgotada {
            if (lleno) throw new CapacidadAgotada("llena");
            atendidos.incrementAndGet();
            return CompletableFuture.completedFuture(new Acuse(d.idMensaje, "PERSISTIDO", ""));
        }

        @Override
        public String estadoNodo(Current actual) { return "{}"; }
    }

    private static IRecepcionDatagramasPrx publicar(Communicator com, String nombre, IRecepcionDatagramas servant) {
        var adaptador = com.createObjectAdapterWithEndpoints(nombre, "tcp -h 127.0.0.1");
        var proxy = adaptador.add(servant, Util.stringToIdentity("IRecepcionDatagramas"));
        adaptador.activate();
        // sin la optimizacion local para que pase por TCP como en el despliegue
        return IRecepcionDatagramasPrx.uncheckedCast(proxy).ice_collocationOptimized(false).ice_invocationTimeout(3000);
    }

    private static List<Acuse> enviar(IRecepcionDatagramas gateway, int desde, int cuantos) throws Exception {
        var pendientes = new ArrayList<CompletableFuture<Acuse>>();
        for (int i = desde; i < desde + cuantos; i++)
            pendientes.add(gateway.recibirAsync(new Datagrama("m" + i, "SMART_METER", "x"), null).toCompletableFuture());
        return pendientes.stream().map(CompletableFuture::join).toList();
    }

    @Test
    void reparteEntreReplicasYSigueSiUnaSeCae() throws Exception {
        try (var com = Util.initialize(); var otro = Util.initialize()) {
            var uno = new WorkerFalso();
            var dos = new WorkerFalso();
            var proxyUno = publicar(com, "w1", uno);
            var segundo = Util.initialize();
            var proxyDos = com.stringToProxy(publicar(segundo, "w2", dos).toString());
            try (var gateway = new ServicioGatewayAmi(List.of(proxyUno,
                    IRecepcionDatagramasPrx.uncheckedCast(proxyDos).ice_invocationTimeout(3000)), 200, 5)) {
                enviar(gateway, 0, 100);
                assertEquals(50, uno.atendidos.get());
                assertEquals(50, dos.atendidos.get());

                segundo.destroy();   // se cae la segunda replica
                var acuses = enviar(gateway, 100, 100);
                assertEquals(100, acuses.size());
                assertTrue(acuses.stream().allMatch(a -> a.estado.equals("PERSISTIDO")));
                assertEquals(150, uno.atendidos.get());

                uno.lleno = true;    // y la que queda se llena: el rechazo llega hasta quien envia
                var error = assertThrows(CompletionException.class, () -> enviar(gateway, 200, 1));
                assertTrue(error.getCause() instanceof CapacidadAgotada
                        || error.getCause() instanceof ServicioNoDisponible);
            }
        }
    }
}
