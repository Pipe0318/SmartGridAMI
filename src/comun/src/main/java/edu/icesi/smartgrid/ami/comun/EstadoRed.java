package edu.icesi.smartgrid.ami.comun;

/** Estados que pide R4 para el mapa. El orden es la severidad (mayor = peor). */
public enum EstadoRed {
    NORMAL, ADVERTENCIA_SOBRECARGA, SOSPECHA_FRAUDE, CORTE_ENERGIA;

    public static EstadoRed peor(EstadoRed a, EstadoRed b) {
        return a.ordinal() >= b.ordinal() ? a : b;
    }
}
