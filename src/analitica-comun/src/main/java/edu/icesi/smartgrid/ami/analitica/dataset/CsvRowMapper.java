package edu.icesi.smartgrid.ami.analitica.dataset;

/** Converts one row using a caller-supplied, explicit semantic mapping. */
@FunctionalInterface
public interface CsvRowMapper<T> {
    T map(CsvRow row, CsvColumnMapping mapping) throws RecordMappingException;
}
