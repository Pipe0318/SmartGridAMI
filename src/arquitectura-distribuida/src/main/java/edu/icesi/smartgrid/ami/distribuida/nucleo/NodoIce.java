package edu.icesi.smartgrid.ami.distribuida.nucleo;

import com.zeroc.Ice.Communicator;
import com.zeroc.Ice.InitializationData;
import com.zeroc.Ice.ObjectAdapter;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.comun.Entorno;

/** Arranque comun de Ice (el broker de objetos entre nodos, sobre TCP/IP). */
public final class NodoIce {
    private NodoIce() { }

    public static Communicator iniciar() {
        var propiedades = Util.createProperties();
        propiedades.setProperty("Ice.MessageSizeMax", "16384");
        propiedades.setProperty("Ice.ThreadPool.Server.Size", "4");
        propiedades.setProperty("Ice.ThreadPool.Server.SizeMax", Entorno.texto("AMI_ICE_HILOS", "16"));
        propiedades.setProperty("Ice.ThreadPool.Client.Size", "2");
        propiedades.setProperty("Ice.ThreadPool.Client.SizeMax", "8");
        propiedades.setProperty("Ice.Default.InvocationTimeout", Entorno.texto("AMI_ICE_TIMEOUT_MS", "20000"));
        // los reintentos los decide cada componente (gateway, worker), no el runtime
        propiedades.setProperty("Ice.RetryIntervals", "-1");
        var datos = new InitializationData();
        datos.properties = propiedades;
        return Util.initialize(datos);
    }

    public static ObjectAdapter adaptador(Communicator com, String nombre, String endpointsPorDefecto) {
        return com.createObjectAdapterWithEndpoints(nombre,
                Entorno.texto("AMI_" + nombre.toUpperCase() + "_ENDPOINTS", endpointsPorDefecto));
    }
}
