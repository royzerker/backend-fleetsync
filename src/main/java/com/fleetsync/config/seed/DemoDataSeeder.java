package com.fleetsync.config.seed;

import com.fleetsync.repository.MetricSnapshotRepository;
import com.fleetsync.service.KpiSnapshotService;
import com.fleetsync.entity.enums.PeriodType;
import java.util.Map;
import java.util.LinkedHashMap;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.fleetsync.config.FleetsyncProperties;
import com.fleetsync.entity.Client;
import com.fleetsync.entity.Contract;
import com.fleetsync.entity.ContractSla;
import com.fleetsync.entity.Invoice;
import com.fleetsync.entity.InvoiceItem;
import com.fleetsync.entity.MaintenanceRecord;
import com.fleetsync.entity.Payment;
import com.fleetsync.entity.UserAccount;
import com.fleetsync.entity.Vehicle;
import com.fleetsync.entity.VehicleInspection;
import com.fleetsync.entity.VehicleStatusHistory;
import com.fleetsync.entity.enums.AlertSeverity;
import com.fleetsync.entity.enums.AlertType;
import com.fleetsync.entity.enums.BillingFrequency;
import com.fleetsync.entity.enums.ClientType;
import com.fleetsync.entity.enums.ContractStatus;
import com.fleetsync.entity.enums.DocumentType;
import com.fleetsync.entity.enums.FuelType;
import com.fleetsync.entity.enums.InspectionType;
import com.fleetsync.entity.enums.InvoiceDocumentType;
import com.fleetsync.entity.enums.InvoiceItemType;
import com.fleetsync.entity.enums.InvoiceStatus;
import com.fleetsync.entity.enums.MaintenanceStatus;
import com.fleetsync.entity.enums.MaintenanceType;
import com.fleetsync.entity.enums.MeasurementPeriod;
import com.fleetsync.entity.enums.PaymentMethod;
import com.fleetsync.entity.enums.RoleCode;
import com.fleetsync.entity.enums.Transmission;
import com.fleetsync.entity.enums.VehicleStatus;
import com.fleetsync.repository.ClientRepository;
import com.fleetsync.repository.ContractRepository;
import com.fleetsync.repository.ContractSlaRepository;
import com.fleetsync.repository.InvoiceRepository;
import com.fleetsync.repository.MaintenanceRecordRepository;
import com.fleetsync.repository.PaymentRepository;
import com.fleetsync.repository.RoleRepository;
import com.fleetsync.repository.SlaMetricRepository;
import com.fleetsync.repository.UserAccountRepository;
import com.fleetsync.repository.VehicleBrandRepository;
import com.fleetsync.repository.VehicleCategoryRepository;
import com.fleetsync.repository.VehicleInspectionRepository;
import com.fleetsync.repository.VehicleModelRepository;
import com.fleetsync.repository.VehicleRepository;
import com.fleetsync.repository.VehicleStatusHistoryRepository;

import com.fleetsync.service.AlertService;
import com.fleetsync.service.AlertService.AlertRequest;
import com.fleetsync.service.AlertService.AlertTarget;

import lombok.RequiredArgsConstructor;

/**
 * Datos de demostración (solo perfil dev con {@code SEED_DEMO_DATA=true}).
 * Migrados de los INSERT de {@code database/modelo_logico.sql} (CLAUDE.md §5.3):
 * idempotentes por clave natural y con las FK resueltas por clave natural.
 * <p>
 * Diferencias con el script original:
 * <ul>
 * <li>{@code total_amount} de los contratos se calcula (días inclusivos × tarifa):
 * CTR-2026-001042 queda en 3 540.00 (el script tenía 3 480.00).</li>
 * <li>Los contratos ACTIVO/VENCIDO llevan aprobación (D-13) y acta de ENTREGA.</li>
 * <li>Cada vehículo tiene su fila inicial en {@code vehicle_status_history}.</li>
 * <li>El mantenimiento EN_PROCESO tiene {@code started_at}.</li>
 * </ul>
 */
@Component
@RequiredArgsConstructor
public class DemoDataSeeder {

    private static final String INITIAL_LOAD_REASON = "Carga inicial de datos";

    private final FleetsyncProperties properties;
    private final Clock clock;
    private final PasswordEncoder passwordEncoder;
    private final RoleRepository roleRepository;
    private final UserAccountRepository userRepository;
    private final ClientRepository clientRepository;
    private final VehicleBrandRepository brandRepository;
    private final VehicleModelRepository modelRepository;
    private final VehicleCategoryRepository categoryRepository;
    private final VehicleRepository vehicleRepository;
    private final VehicleStatusHistoryRepository statusHistoryRepository;
    private final ContractRepository contractRepository;
    private final VehicleInspectionRepository inspectionRepository;
    private final SlaMetricRepository slaMetricRepository;
    private final ContractSlaRepository contractSlaRepository;
    private final InvoiceRepository invoiceRepository;
    private final PaymentRepository paymentRepository;
    private final MaintenanceRecordRepository maintenanceRepository;
    private final AlertService alertService;
    private final KpiSnapshotService kpiSnapshotService;
    private final MetricSnapshotRepository metricSnapshotRepository;

    @Transactional
    public void seed() {
        seedUsers();
        seedClients();
        seedVehicles();
        seedContracts();
        seedContractSlas();
        seedInvoicesAndPayments();
        seedMaintenance();
        seedAlerts();
        seedKpiSnapshots();
    }

    // ------------------------------------------------------------------ usuarios y clientes

    private void seedUsers() {
        user("admin@fleetsync.com", "Administrador General", "999111222", RoleCode.ADMINISTRADOR);
        user("operador@fleetsync.com", "Luis Operador", "999333444", RoleCode.OPERADOR);
        user("finanzas@fleetsync.com", "Rosa Finanzas", "999555666", RoleCode.FINANZAS);
        user("carlos@mail.com", "Carlos Ramirez", "987654321", RoleCode.CLIENTE);
    }

    private void seedClients() {
        client("45678912", "Carlos Ramirez", "carlos@mail.com", "987654321", "Q45678912", "2029-05-10", "carlos@mail.com");
        client("41235678", "Maria Torres", "maria@mail.com", "912345678", "Q41235678", "2028-11-20", null);
        client("40098712", "Jorge Salas", "jorge@mail.com", "998877665", "Q40098712", "2027-03-15", null);
        client("47712398", "Ana Quispe", "ana@mail.com", "955443322", "Q47712398", "2030-01-30", null);
    }

    private void user(String email, String fullName, String phone, RoleCode roleCode) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            return;
        }
        UserAccount user = new UserAccount();
        user.setRole(roleRepository.findByCode(roleCode).orElseThrow());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(properties.seed().defaultPassword()));
        user.setFullName(fullName);
        user.setPhone(phone);
        userRepository.save(user);
    }

    private void client(String dni, String fullName, String email, String phone, String license,
            String licenseExpiry, String accountEmail) {
        if (clientRepository.findByDocumentTypeAndDocumentNumber(DocumentType.DNI, dni).isPresent()) {
            return;
        }
        Client client = new Client();
        client.setClientType(ClientType.PERSONA);
        client.setDocumentType(DocumentType.DNI);
        client.setDocumentNumber(dni);
        client.setFullName(fullName);
        client.setEmail(email);
        client.setPhone(phone);
        client.setDriverLicenseNumber(license);
        client.setDriverLicenseExpiry(LocalDate.parse(licenseExpiry));
        if (accountEmail != null) {
            client.setUserAccount(userRepository.findByEmailIgnoreCase(accountEmail).orElseThrow());
        }
        clientRepository.save(client);
    }

    // ------------------------------------------------------------------ flota

    private void seedVehicles() {
        vehicle("ABC-123", "Toyota", "Yaris", "HATCHBACK", 2023, "Blanco", FuelType.GASOLINA, Transmission.MANUAL,
                18500, "60.00", VehicleStatus.ALQUILADO, "-12.046374", "-77.042793");
        vehicle("XYZ-789", "Kia", "Rio", "HATCHBACK", 2022, "Rojo", FuelType.GASOLINA, Transmission.MANUAL,
                25300, "95.00", VehicleStatus.ALQUILADO, "-12.121000", "-77.030000");
        vehicle("LMN-456", "Hyundai", "Tucson", "SUV", 2022, "Gris", FuelType.GASOLINA, Transmission.AUTOMATICA,
                40100, "180.00", VehicleStatus.ALQUILADO, "-12.090000", "-77.050000");
        vehicle("QRS-321", "Toyota", "Corolla", "SEDAN", 2023, "Negro", FuelType.HIBRIDO, Transmission.AUTOMATICA,
                12000, "120.00", VehicleStatus.DISPONIBLE, "-12.070000", "-77.035000");
        vehicle("HLX-900", "Toyota", "Hilux", "PICKUP", 2024, "Plata", FuelType.DIESEL, Transmission.MANUAL,
                5000, "220.00", VehicleStatus.MANTENIMIENTO, null, null);
    }

    private void vehicle(String plate, String brandName, String modelName, String categoryCode, int year,
            String color, FuelType fuel, Transmission transmission, int mileage, String dailyRate,
            VehicleStatus status, String latitude, String longitude) {
        if (vehicleRepository.findByPlate(plate).isPresent()) {
            return;
        }
        var brand = brandRepository.findByNameIgnoreCase(brandName).orElseThrow();
        Vehicle vehicle = new Vehicle();
        vehicle.setModel(modelRepository.findByBrandAndNameIgnoreCase(brand, modelName).orElseThrow());
        vehicle.setCategory(categoryRepository.findByCode(categoryCode).orElseThrow());
        vehicle.setPlate(plate);
        vehicle.setManufactureYear((short) year);
        vehicle.setColor(color);
        vehicle.setFuelType(fuel);
        vehicle.setTransmission(transmission);
        vehicle.setMileageKm(mileage);
        vehicle.setDailyRate(new BigDecimal(dailyRate));
        vehicle.setStatus(status);
        if (latitude != null) {
            vehicle.setCurrentLatitude(new BigDecimal(latitude));
            vehicle.setCurrentLongitude(new BigDecimal(longitude));
            vehicle.setLastLocationAt(Instant.now(clock));
        }
        vehicleRepository.save(vehicle);

        VehicleStatusHistory history = new VehicleStatusHistory();
        history.setVehicle(vehicle);
        history.setNewStatus(status);
        history.setReason(INITIAL_LOAD_REASON);
        statusHistoryRepository.save(history);
    }

    // ------------------------------------------------------------------ contratos

    private void seedContracts() {
        contract("CTR-2026-001042", "45678912", "ABC-123", "2026-08-01", "2026-09-28", "500.00",
                BillingFrequency.MENSUAL, ContractStatus.ACTIVO);
        contract("CTR-2026-001041", "41235678", "XYZ-789", "2026-09-10", "2026-10-15", "500.00",
                BillingFrequency.UNICA, ContractStatus.ACTIVO);
        contract("CTR-2026-001038", "40098712", "LMN-456", "2026-07-01", "2026-07-31", "800.00",
                BillingFrequency.UNICA, ContractStatus.VENCIDO);
    }

    private void contract(String number, String clientDni, String plate, String start, String end, String deposit,
            BillingFrequency frequency, ContractStatus status) {
        if (contractRepository.findByContractNumber(number).isPresent()) {
            return;
        }
        UserAccount operator = userRepository.findByEmailIgnoreCase("operador@fleetsync.com").orElseThrow();
        Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
        LocalDate startDate = LocalDate.parse(start);
        LocalDate endDate = LocalDate.parse(end);
        long days = ChronoUnit.DAYS.between(startDate, endDate) + 1;

        Contract contract = new Contract();
        contract.setContractNumber(number);
        contract.setClient(clientRepository.findByDocumentTypeAndDocumentNumber(DocumentType.DNI, clientDni).orElseThrow());
        contract.setVehicle(vehicle);
        contract.setCreatedBy(operator);
        contract.setStartDate(startDate);
        contract.setEndDate(endDate);
        contract.setDailyRate(vehicle.getDailyRate());
        contract.setTotalAmount(vehicle.getDailyRate().multiply(BigDecimal.valueOf(days)));
        contract.setDepositAmount(new BigDecimal(deposit));
        contract.setBillingFrequency(frequency);
        contract.setStatus(status);
        contract.setApprovedAt(atLima(startDate.minusDays(1), 10));
        contract.setApprovedBy(operator);
        contractRepository.save(contract);

        VehicleInspection delivery = new VehicleInspection();
        delivery.setContract(contract);
        delivery.setInspectionType(InspectionType.ENTREGA);
        delivery.setMileageKm(vehicle.getMileageKm());
        delivery.setFuelLevelPct((short) 100);
        delivery.setExteriorCondition("Sin observaciones");
        delivery.setInteriorCondition("Sin observaciones");
        delivery.setInspectedBy(operator);
        delivery.setInspectedAt(atLima(startDate, 9));
        inspectionRepository.save(delivery);
    }

    private void seedContractSlas() {
        contractSla("CTR-2026-001042", "DISPONIBILIDAD", "95.00", "5.00");
        contractSla("CTR-2026-001042", "TIEMPO_REEMPLAZO", "24.00", "2.00");
        contractSla("CTR-2026-001041", "DISPONIBILIDAD", "95.00", "5.00");
    }

    private void contractSla(String contractNumber, String metricCode, String threshold, String penalty) {
        Contract contract = contractRepository.findByContractNumber(contractNumber).orElseThrow();
        var metric = slaMetricRepository.findByCode(metricCode).orElseThrow();
        if (contractSlaRepository.existsByContractAndSlaMetric(contract, metric)) {
            return;
        }
        ContractSla sla = new ContractSla();
        sla.setContract(contract);
        sla.setSlaMetric(metric);
        sla.setThresholdValue(new BigDecimal(threshold));
        sla.setMeasurementPeriod(MeasurementPeriod.MENSUAL);
        sla.setPenaltyPct(new BigDecimal(penalty));
        contractSlaRepository.save(sla);
    }

    // ------------------------------------------------------------------ facturación

    private void seedInvoicesAndPayments() {
        invoice("CTR-2026-001042", 889, "2026-09-01", "2026-10-15", "2026-09-01", "2026-09-28",
                "1423.73", "256.27", "1680.00", InvoiceStatus.PARCIAL,
                "Alquiler Toyota Yaris ABC-123 - septiembre 2026 (28 dias, sin IGV)");
        invoice("CTR-2026-001038", 870, "2026-07-01", "2026-07-10", "2026-07-01", "2026-07-31",
                "4728.81", "851.19", "5580.00", InvoiceStatus.VENCIDA,
                "Alquiler Hyundai Tucson LMN-456 - julio 2026 (31 dias, sin IGV)");

        payment(889, "1230.00", "2026-09-07", PaymentMethod.TRANSFERENCIA, "REC-00234", "OP-778812");
        payment(870, "2000.00", "2026-07-05", PaymentMethod.YAPE, "REC-00198", null);
    }

    private void invoice(String contractNumber, int sequence, String issue, String due, String periodStart,
            String periodEnd, String subtotal, String tax, String total, InvoiceStatus status,
            String itemDescription) {
        if (invoiceRepository.findBySeriesAndSequenceNumber("B001", sequence).isPresent()) {
            return;
        }
        Invoice invoice = new Invoice();
        invoice.setContract(contractRepository.findByContractNumber(contractNumber).orElseThrow());
        invoice.setDocumentType(InvoiceDocumentType.BOLETA);
        invoice.setSeries("B001");
        invoice.setSequenceNumber(sequence);
        invoice.setIssueDate(LocalDate.parse(issue));
        invoice.setDueDate(LocalDate.parse(due));
        invoice.setBillingPeriodStart(LocalDate.parse(periodStart));
        invoice.setBillingPeriodEnd(LocalDate.parse(periodEnd));
        invoice.setSubtotal(new BigDecimal(subtotal));
        invoice.setTaxAmount(new BigDecimal(tax));
        invoice.setTotalAmount(new BigDecimal(total));
        invoice.setStatus(status);

        InvoiceItem item = new InvoiceItem();
        item.setItemType(InvoiceItemType.ALQUILER);
        item.setDescription(itemDescription);
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(new BigDecimal(subtotal));
        invoice.addItem(item);

        invoiceRepository.save(invoice);
    }

    private void payment(int invoiceSequence, String amount, String date, PaymentMethod method, String receipt,
            String operationReference) {
        if (paymentRepository.findByReceiptNumber(receipt).isPresent()) {
            return;
        }
        Payment payment = new Payment();
        payment.setInvoice(invoiceRepository.findBySeriesAndSequenceNumber("B001", invoiceSequence).orElseThrow());
        payment.setAmount(new BigDecimal(amount));
        payment.setPaymentDate(LocalDate.parse(date));
        payment.setPaymentMethod(method);
        payment.setReceiptNumber(receipt);
        payment.setOperationReference(operationReference);
        payment.setRegisteredBy(userRepository.findByEmailIgnoreCase("finanzas@fleetsync.com").orElseThrow());
        paymentRepository.save(payment);
    }

    // ------------------------------------------------------------------ mantenimiento y alertas

    private void seedMaintenance() {
        maintenance("HLX-900", "2026-10-05", MaintenanceStatus.EN_PROCESO, 5000, "Mantenimiento de 5 000 km");
        maintenance("QRS-321", "2026-10-20", MaintenanceStatus.PROGRAMADO, 15000, "Mantenimiento de 15 000 km");
    }

    private void maintenance(String plate, String scheduled, MaintenanceStatus status, int mileage,
            String description) {
        Vehicle vehicle = vehicleRepository.findByPlate(plate).orElseThrow();
        LocalDate scheduledDate = LocalDate.parse(scheduled);
        if (maintenanceRepository.existsByVehicleAndScheduledDate(vehicle, scheduledDate)) {
            return;
        }
        MaintenanceRecord record = new MaintenanceRecord();
        record.setVehicle(vehicle);
        record.setMaintenanceType(MaintenanceType.PREVENTIVO);
        record.setStatus(status);
        record.setScheduledDate(scheduledDate);
        if (status == MaintenanceStatus.EN_PROCESO) {
            record.setStartedAt(atLima(scheduledDate, 8));
        }
        record.setMileageKm(mileage);
        record.setWorkshopName("Taller Toyota Surquillo");
        record.setDescription(description);
        record.setCreatedBy(userRepository.findByEmailIgnoreCase("operador@fleetsync.com").orElseThrow());
        maintenanceRepository.save(record);
    }

    /** Pasa por {@link AlertService} para crear también las notificaciones de los destinatarios. */
    private void seedAlerts() {
        Invoice overdue = invoiceRepository.findBySeriesAndSequenceNumber("B001", 870).orElseThrow();
        alertService.raise(new AlertRequest(AlertType.FACTURA_VENCIDA, AlertSeverity.ALTA,
                "Factura " + overdue.getInvoiceNumber() + " vencida",
                "El cliente Jorge Salas tiene un saldo vencido de S/ 3,580.00",
                AlertTarget.invoice(overdue.getId()), LocalDate.parse("2026-07-10")));
    }

    private Instant atLima(LocalDate date, int hour) {
        return date.atTime(LocalTime.of(hour, 0)).atZone(properties.timezone()).toInstant();
    }

    // ------------------------------------------------------------------ KPIs (PRD-10 HU-10-03)

    /**
     * 90 días de snapshots sintéticos (hasta anteayer; ayer lo guarda KpiSnapshotJob) para
     * que los reportes tengan historia en la demo. Valores deterministas por fecha, en rangos
     * coherentes con la flota del seed; semanas y meses completos se agregan de los diarios.
     * Solo en el primer arranque: después los días los guarda el job con datos reales.
     */
    private void seedKpiSnapshots() {
        if (metricSnapshotRepository.count() > 0) {
            return;
        }
        LocalDate last = LocalDate.now(clock).minusDays(2);
        LocalDate first = last.minusDays(89);
        for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
            java.util.Random random = new java.util.Random(day.toEpochDay());
            double wave = Math.sin(day.toEpochDay() / 9.0);
            boolean weekend = day.getDayOfWeek().getValue() >= 6;
            Map<String, BigDecimal> values = new LinkedHashMap<>();
            values.put(KpiSnapshotService.OCUPACION_FLOTA, decimal(62 + 12 * wave + random.nextDouble() * 6));
            values.put(KpiSnapshotService.INGRESOS_PERIODO,
                    decimal(weekend ? 600 + random.nextDouble() * 900 : 1800 + random.nextDouble() * 1600));
            values.put(KpiSnapshotService.TASA_MOROSIDAD, decimal(8 + 2.5 * Math.cos(day.toEpochDay() / 15.0) + random.nextDouble()));
            values.put(KpiSnapshotService.CLIENTES_MOROSOS, BigDecimal.valueOf(1 + random.nextInt(3)));
            values.put(KpiSnapshotService.CUMPLIMIENTO_SLA, decimal(Math.min(100, 93 + random.nextDouble() * 8)));
            values.put(KpiSnapshotService.CONTRATOS_ACTIVOS, BigDecimal.valueOf(3 + Math.round(2 + 2 * wave)));
            kpiSnapshotService.saveIfAbsent(PeriodType.DIARIO, day, day, values);
        }
        for (LocalDate monday = first.with(java.time.temporal.TemporalAdjusters.nextOrSame(java.time.DayOfWeek.MONDAY));
                !monday.plusDays(6).isAfter(last); monday = monday.plusWeeks(1)) {
            kpiSnapshotService.aggregate(PeriodType.SEMANAL, monday, monday.plusDays(6));
        }
        for (LocalDate month = first.withDayOfMonth(1).plusMonths(first.getDayOfMonth() == 1 ? 0 : 1);
                !month.plusMonths(1).minusDays(1).isAfter(last); month = month.plusMonths(1)) {
            kpiSnapshotService.aggregate(PeriodType.MENSUAL, month, month.plusMonths(1).minusDays(1));
        }
    }

    private static BigDecimal decimal(double value) {
        return BigDecimal.valueOf(value).setScale(2, java.math.RoundingMode.HALF_UP);
    }
}
