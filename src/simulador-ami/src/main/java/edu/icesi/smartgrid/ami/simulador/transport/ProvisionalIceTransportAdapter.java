package edu.icesi.smartgrid.ami.simulador.transport;

import ami.p2contractproposalv1.AcknowledgementLevel;
import ami.p2contractproposalv1.AffectedAssetKind;
import ami.p2contractproposalv1.FieldReportEnvelope;
import ami.p2contractproposalv1.FieldReportKind;
import ami.p2contractproposalv1.IIngresoReportesCampoPrx;
import ami.p2contractproposalv1.IRecepcionDatagramasPrx;
import ami.p2contractproposalv1.IngestionReceipt;
import ami.p2contractproposalv1.MessageMetadata;
import ami.p2contractproposalv1.R12Telemetry;
import ami.p2contractproposalv1.ReceiptStatus;
import ami.p2contractproposalv1.SourceKind;
import ami.p2contractproposalv1.TelemetryEnvelope;
import ami.p2contractproposalv1.TelemetryEventCode;
import com.zeroc.Ice.Communicator;
import com.zeroc.Ice.ConnectFailedException;
import com.zeroc.Ice.InitializationData;
import com.zeroc.Ice.InvocationTimeoutException;
import com.zeroc.Ice.LocalException;
import com.zeroc.Ice.ObjectPrx;
import com.zeroc.Ice.Properties;
import com.zeroc.Ice.Util;
import edu.icesi.smartgrid.ami.simulador.generation.TelemetryReading;
import edu.icesi.smartgrid.ami.simulador.scenario.FieldReport;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Ice 3.7 client for P2-CONTRACT-01 v0.1. This is a productive, configurable adapter for the
 * provisional contract; it is not an officially shared/approved team contract. One call is made per
 * message, without retries. A receipt stage is retained as reported and never means persistence.
 */
public final class ProvisionalIceTransportAdapter implements TransportAdapter {
    private static final DateTimeFormatter REPORT_TIMESTAMP =
            DateTimeFormatter.ofPattern("uuuu-MM-dd HH:mm:ss", Locale.ROOT);

    private final Communicator communicator;
    private final IRecepcionDatagramasPrx telemetryProxy;
    private final IIngresoReportesCampoPrx fieldReportProxy;
    private final IceClientConfiguration configuration;
    private final AtomicBoolean closed = new AtomicBoolean();

    private ProvisionalIceTransportAdapter(Communicator communicator,
            IRecepcionDatagramasPrx telemetryProxy, IIngresoReportesCampoPrx fieldReportProxy,
            IceClientConfiguration configuration) {
        this.communicator = communicator;
        this.telemetryProxy = telemetryProxy;
        this.fieldReportProxy = fieldReportProxy;
        this.configuration = configuration;
    }

    public static ProvisionalIceTransportAdapter connect(IceClientConfiguration configuration) {
        Objects.requireNonNull(configuration, "configuration");
        Properties properties = Util.createProperties();
        properties.setProperty("Ice.Default.CollocationOptimized", "0");
        properties.setProperty("Ice.Warn.Connections", "0");
        InitializationData initialization = new InitializationData();
        initialization.properties = properties;
        Communicator communicator = Util.initialize(initialization);
        try {
            ObjectPrx telemetryBase = communicator.stringToProxy(configuration.telemetryProxy())
                    .ice_collocationOptimized(false)
                    .ice_invocationTimeout(configuration.invocationTimeoutMillis());
            ObjectPrx reportBase = communicator.stringToProxy(configuration.fieldReportProxy())
                    .ice_collocationOptimized(false)
                    .ice_invocationTimeout(configuration.invocationTimeoutMillis());
            IRecepcionDatagramasPrx telemetry = IRecepcionDatagramasPrx.checkedCast(telemetryBase);
            IIngresoReportesCampoPrx reports = IIngresoReportesCampoPrx.checkedCast(reportBase);
            if (telemetry == null || reports == null) {
                throw new IllegalArgumentException("configured references do not implement P2-CONTRACT-01 v0.1 interfaces");
            }
            return new ProvisionalIceTransportAdapter(communicator, telemetry, reports, configuration);
        } catch (RuntimeException | Error failure) {
            communicator.destroy();
            throw failure;
        }
    }

    @Override
    public TransportResult send(TransportEnvelope message) {
        Objects.requireNonNull(message, "message");
        if (closed.get()) {
            return TransportResult.sendFailed(message.messageId(), "AdapterClosed", "adapter is closed");
        }
        try {
            IngestionReceipt receipt = switch (message.sourceKind()) {
                case SMART_METER, MACRO_METER -> telemetryProxy
                        .ice_invocationTimeout(configuration.invocationTimeoutMillis())
                        .receiveTelemetry(toTelemetryEnvelope(message));
                case FIELD_TERMINAL -> fieldReportProxy
                        .ice_invocationTimeout(configuration.invocationTimeoutMillis())
                        .receiveFieldReport(toFieldReportEnvelope(message));
            };
            return fromReceipt(message, receipt);
        } catch (InvocationTimeoutException timeout) {
            return TransportResult.timedOut(message.messageId(), safeMessage(timeout));
        } catch (ConnectFailedException connectionFailure) {
            return TransportResult.connectionFailed(message.messageId(), connectionFailure.getClass().getName(),
                    safeMessage(connectionFailure));
        } catch (IllegalArgumentException mappingFailure) {
            return TransportResult.protocolError(message.messageId(), safeMessage(mappingFailure));
        } catch (LocalException transportFailure) {
            return TransportResult.sendFailed(message.messageId(), transportFailure.getClass().getName(),
                    safeMessage(transportFailure));
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            boolean interrupted = Thread.interrupted();
            try {
                communicator.destroy();
            } finally {
                if (interrupted) Thread.currentThread().interrupt();
            }
        }
    }

    public boolean isClosed() { return closed.get(); }

    private static TelemetryEnvelope toTelemetryEnvelope(TransportEnvelope message) {
        if (!(message.payload() instanceof TelemetryReading reading)) {
            throw new IllegalArgumentException("telemetry source requires TelemetryReading");
        }
        R12Telemetry payload = new R12Telemetry(reading.meterId().value(), reading.transformerId().value(),
                reading.timestamp(), finiteDouble(reading.voltageRms(), "voltageRms"),
                finiteDouble(reading.activePower(), "activePower"), finiteDouble(reading.cumulativeKwh(), "cumulativeKwh"),
                mapEventCode(reading.eventCode()));
        SourceKind sourceKind = switch (message.sourceKind()) {
            case SMART_METER -> SourceKind.SmartMeter;
            case MACRO_METER -> SourceKind.MacroMeter;
            case FIELD_TERMINAL -> throw new IllegalArgumentException("field terminal cannot use R12 telemetry");
        };
        return new TelemetryEnvelope(payload, metadata(message, sourceKind));
    }

    private FieldReportEnvelope toFieldReportEnvelope(TransportEnvelope message) {
        if (!(message.payload() instanceof FieldReport report)) {
            throw new IllegalArgumentException("field terminal source requires FieldReport");
        }
        FieldReportKind reportKind = switch (report.reportKind()) {
            case PRIMARY_FUSE_BLOWN -> FieldReportKind.PrimaryFuseBlown;
            case DIELECTRIC_OIL_DEGRADATION -> FieldReportKind.DielectricOilDegradation;
            case SERVICE_CONNECTION_TAMPERING -> FieldReportKind.ServiceConnectionTampering;
            case TRANSFORMER_OVERLOADED -> FieldReportKind.TransformerOverloaded;
        };
        AffectedAssetKind assetKind = switch (report.affectedAssetKind()) {
            case PRIMARY_FUSE -> AffectedAssetKind.PrimaryFuse;
            case TRANSFORMER -> AffectedAssetKind.Transformer;
            case SERVICE_CONNECTION -> AffectedAssetKind.ServiceConnection;
        };
        LocalDateTime reportTime = LocalDateTime.ofInstant(report.reportedAt(), configuration.fieldReportZone());
        ami.p2contractproposalv1.FieldReport payload = new ami.p2contractproposalv1.FieldReport(
                report.terminalId().value(), assetKind, report.affectedAssetId().value(),
                REPORT_TIMESTAMP.format(reportTime), reportKind);
        return new FieldReportEnvelope(payload, metadata(message, SourceKind.FieldTerminal));
    }

    private static MessageMetadata metadata(TransportEnvelope message, SourceKind sourceKind) {
        return new MessageMetadata(message.messageId(), message.runId(), sourceKind, message.sequenceNumber());
    }

    private static TelemetryEventCode mapEventCode(String code) {
        return switch (code) {
            case "Normal" -> TelemetryEventCode.Normal;
            case "VoltageDrop" -> TelemetryEventCode.VoltageDrop;
            case "Overload" -> TelemetryEventCode.Overload;
            case "LastGasp" -> TelemetryEventCode.LastGasp;
            case "Tamper" -> TelemetryEventCode.Tamper;
            case "Overvoltage" -> TelemetryEventCode.Overvoltage;
            case "PowerOutage" -> TelemetryEventCode.PowerOutage;
            default -> throw new IllegalArgumentException("event code is outside the provisional mapping: " + code);
        };
    }

    private static double finiteDouble(BigDecimal value, String field) {
        double converted = value.doubleValue();
        if (!Double.isFinite(converted) || (converted == 0.0d && value.signum() != 0)) {
            throw new IllegalArgumentException(field + " cannot be represented as a non-zero finite Slice double");
        }
        return converted;
    }

    private static TransportResult fromReceipt(TransportEnvelope message, IngestionReceipt receipt) {
        if (receipt == null || receipt.status == null || receipt.acknowledgementLevel == null
                || receipt.messageId == null) {
            return TransportResult.protocolError(message.messageId(), "receiver returned an incomplete receipt");
        }
        if (!message.messageId().equals(receipt.messageId)) {
            return TransportResult.protocolError(message.messageId(), "receipt messageId did not match request");
        }
        String status = receipt.status.toString();
        String stage = receipt.acknowledgementLevel.toString();
        if (receipt.status == ReceiptStatus.Rejected) {
            return TransportResult.rejected(message.messageId(), status, receipt.reasonCode);
        }
        if (receipt.status == ReceiptStatus.Accepted && receipt.acknowledgementLevel != AcknowledgementLevel.None) {
            return TransportResult.acknowledged(message.messageId(), status, stage, receipt.reasonCode);
        }
        return TransportResult.unclassifiedResponse(message.messageId(), status, stage, receipt.reasonCode);
    }

    private static String safeMessage(Throwable failure) {
        return failure.getMessage() == null ? "" : failure.getMessage();
    }
}
