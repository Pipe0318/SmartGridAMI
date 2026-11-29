package edu.icesi.smartgrid.ami.monolith;

import java.time.LocalDateTime;
public record FieldReport(String terminalId, AssetKind affectedAssetKind, String affectedAssetId, LocalDateTime reportedAt, String reportKind) {
    public FieldReport {
        terminalId=Validation.id(terminalId,"terminal_id"); Validation.required(affectedAssetKind,"affected_asset_kind");
        affectedAssetId=Validation.id(affectedAssetId,"affected_asset_id"); reportedAt=Validation.time(reportedAt);
        reportKind=Validation.id(reportKind,"report_kind");
    }
}
