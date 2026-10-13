package com.fleetsync.service.pdf;

import java.awt.Color;
import java.io.ByteArrayOutputStream;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

import org.springframework.stereotype.Component;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.enums.InspectionType;
import com.fleetsync.mapper.ContractMapper;
import com.fleetsync.service.billing.BillingCalculator;
import com.lowagie.text.Document;
import com.lowagie.text.Element;
import com.lowagie.text.Font;
import com.lowagie.text.FontFactory;
import com.lowagie.text.PageSize;
import com.lowagie.text.Paragraph;
import com.lowagie.text.Phrase;
import com.lowagie.text.pdf.PdfPCell;
import com.lowagie.text.pdf.PdfPTable;
import com.lowagie.text.pdf.PdfWriter;

/**
 * PDF del contrato generado al vuelo (PRD-06 HU-06-11): datos, condiciones y
 * actas. No se almacena. Requiere cliente y vehículo (modelo y marca) cargados.
 */
@Component
public class ContractPdfRenderer {

    private static final Color NAVY = new Color(15, 23, 42);
    private static final Color MUTED = new Color(71, 85, 105);
    private static final Color BORDER = new Color(226, 232, 240);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final ZoneId zone;

    public ContractPdfRenderer(FleetsyncProperties properties) {
        this.zone = properties.timezone();
    }

    public byte[] render(Contract contract, List<VehicleInspection> inspections) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Document document = new Document(PageSize.A4, 48, 48, 48, 48);
        PdfWriter.getInstance(document, out);
        document.addTitle("Contrato " + contract.getContractNumber());
        document.addCreator("FleetSync");
        document.open();

        Font title = FontFactory.getFont(FontFactory.HELVETICA_BOLD, 18, NAVY);
        Font subtitle = FontFactory.getFont(FontFactory.HELVETICA, 10, MUTED);
        document.add(new Paragraph("Contrato de alquiler " + contract.getContractNumber(), title));
        Paragraph status = new Paragraph("Estado: " + contract.getStatus().name().replace('_', ' ')
                + "   ·   Emitido el " + contract.getCreatedAt().atZone(zone).format(DATE), subtitle);
        status.setSpacingAfter(16);
        document.add(status);

        Client client = contract.getClient();
        section(document, "Arrendatario");
        document.add(table(
                "Nombre / razón social", client.getFullName(),
                "Documento", client.getDocumentType() + " " + client.getDocumentNumber(),
                "Correo", client.getEmail(),
                "Celular", nullable(client.getPhone()),
                "Licencia", nullable(client.getDriverLicenseNumber())));

        Vehicle vehicle = contract.getVehicle();
        section(document, "Vehículo");
        document.add(table(
                "Vehículo", ContractMapper.vehicleName(vehicle) + " " + vehicle.getManufactureYear(),
                "Placa", vehicle.getPlate(),
                "Color", nullable(vehicle.getColor())));

        section(document, "Condiciones");
        document.add(table(
                "Periodo", contract.getStartDate().format(DATE) + " al " + contract.getEndDate().format(DATE)
                        + " (" + BillingCalculator.rentalDays(contract.getStartDate(), contract.getEndDate()) + " días)",
                "Tarifa diaria", money(contract.getDailyRate()) + " (IGV incluido)",
                "Monto total", money(contract.getTotalAmount()) + " (IGV incluido)",
                "Garantía", money(contract.getDepositAmount()),
                "Facturación", contract.getBillingFrequency().name(),
                "Límite de kilometraje", contract.getMileageLimitKm() != null ? contract.getMileageLimitKm() + " km" : "Sin límite",
                "Tarifa por km extra", contract.getExtraKmRate() != null ? money(contract.getExtraKmRate()) : "—"));

        for (VehicleInspection inspection : inspections) {
            section(document, inspection.getInspectionType() == InspectionType.ENTREGA ? "Acta de entrega" : "Acta de devolución");
            document.add(table(
                    "Fecha", inspection.getInspectedAt().atZone(zone).format(DATE_TIME),
                    "Kilometraje", inspection.getMileageKm() + " km",
                    "Combustible", inspection.getFuelLevelPct() + " %",
                    "Exterior", nullable(inspection.getExteriorCondition()),
                    "Interior", nullable(inspection.getInteriorCondition()),
                    "Daños", inspection.isDamagesFound() ? nullable(inspection.getDamagesDescription()) : "Sin daños"));
        }

        Paragraph note = new Paragraph("Documento generado por FleetSync. Las tarifas incluyen IGV.",
                FontFactory.getFont(FontFactory.HELVETICA_OBLIQUE, 8, MUTED));
        note.setSpacingBefore(24);
        document.add(note);
        document.close();
        return out.toByteArray();
    }

    private static void section(Document document, String text) {
        Paragraph paragraph = new Paragraph(text, FontFactory.getFont(FontFactory.HELVETICA_BOLD, 12, NAVY));
        paragraph.setSpacingBefore(12);
        paragraph.setSpacingAfter(6);
        document.add(paragraph);
    }

    private static PdfPTable table(String... labelValues) {
        PdfPTable table = new PdfPTable(new float[] { 1.2f, 3f });
        table.setWidthPercentage(100);
        Font label = FontFactory.getFont(FontFactory.HELVETICA, 9, MUTED);
        Font value = FontFactory.getFont(FontFactory.HELVETICA, 10, NAVY);
        for (int i = 0; i < labelValues.length; i += 2) {
            table.addCell(cell(labelValues[i], label));
            table.addCell(cell(labelValues[i + 1], value));
        }
        return table;
    }

    private static PdfPCell cell(String text, Font font) {
        PdfPCell cell = new PdfPCell(new Phrase(text, font));
        cell.setBorderColor(BORDER);
        cell.setPadding(6);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        return cell;
    }

    private static String money(BigDecimal amount) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        format.setMinimumFractionDigits(2);
        format.setMaximumFractionDigits(2);
        return "S/ " + format.format(amount);
    }

    private static String nullable(String value) {
        return value == null || value.isBlank() ? "—" : value;
    }
}
