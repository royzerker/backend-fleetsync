package com.fleetsync.config.seed;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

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
import com.fleetsync.service.billing.InvoiceStatusRules;

import lombok.RequiredArgsConstructor;

/** Demo ampliada (fleetsync.seed.extended-data): seis meses de historia para que reportes y KPIs tengan volumen. */
@Component
@RequiredArgsConstructor
public class ExtendedDemoSeeder {
    private static final String MARKER_PLATE = "BXK-101";
    private static final BigDecimal IGV = new BigDecimal("1.18");
    private static final String[] WORKSHOPS = {"Taller Toyota Surquillo", "Hyundai Service La Molina",
            "Kia Motors San Isidro", "Nissan Maquinarias Ate"};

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

    private final Random random = new Random(2026);
    private int contractSeq = 500;
    private int boletaSeq = 100;
    private int facturaSeq = 900;
    private int receiptSeq = 10_000;

    private record VehicleSpec(String plate, String brand, String model, String category, int year, String color,
            FuelType fuel, Transmission transmission, String dailyRate) {
    }

    @Transactional
    public void seed() {
        if (vehicleRepository.findByPlate(MARKER_PLATE).isPresent()) {
            return;
        }
        LocalDate today = LocalDate.now(clock);
        seedStaff();
        List<Client> clients = seedClients();
        List<Vehicle> vehicles = seedVehicles();
        UserAccount operator = userRepository.findByEmailIgnoreCase("operador@fleetsync.com").orElseThrow();
        UserAccount finance = userRepository.findByEmailIgnoreCase("finanzas@fleetsync.com").orElseThrow();

        for (int i = 0; i < vehicles.size(); i++) {
            Vehicle vehicle = vehicles.get(i);
            boolean workshop = i == 3 || i == 9;
            VehicleStatus finalStatus = seedHistory(vehicle, clients, operator, finance, today, workshop);
            if (workshop) {
                finalStatus = VehicleStatus.MANTENIMIENTO;
                maintenance(vehicle, today.minusDays(1), MaintenanceStatus.EN_PROCESO, MaintenanceType.CORRECTIVO,
                        null, "Cambio de pastillas de freno y alineamiento", operator);
            }
            vehicle.setStatus(finalStatus);
            if (finalStatus == VehicleStatus.ALQUILADO) {
                vehicle.setCurrentLatitude(BigDecimal.valueOf(-12.05 + (random.nextDouble() - 0.5) * 0.16)
                        .setScale(6, RoundingMode.HALF_UP));
                vehicle.setCurrentLongitude(BigDecimal.valueOf(-77.04 + (random.nextDouble() - 0.5) * 0.14)
                        .setScale(6, RoundingMode.HALF_UP));
                vehicle.setLastLocationAt(Instant.now(clock));
            }
            vehicleRepository.save(vehicle);
            history(vehicle, finalStatus);
            if (i % 2 == 0) {
                maintenance(vehicle, today.minusDays(40 + random.nextInt(90)), MaintenanceStatus.COMPLETADO,
                        MaintenanceType.PREVENTIVO, new BigDecimal(280 + random.nextInt(9) * 35),
                        "Mantenimiento preventivo de " + (vehicle.getMileageKm() / 5000) * 5 + " 000 km", operator);
            }
            if (i % 5 == 1) {
                maintenance(vehicle, today.plusDays(5 + random.nextInt(20)), MaintenanceStatus.PROGRAMADO,
                        MaintenanceType.PREVENTIVO, null, "Mantenimiento preventivo programado", operator);
            }
        }
        seedPendingRequests(vehicles, clients, operator, today);
    }

    private void seedPendingRequests(List<Vehicle> vehicles, List<Client> clients, UserAccount operator,
            LocalDate today) {
        int created = 0;
        for (Vehicle vehicle : vehicles) {
            if (created == 3 || vehicle.getStatus() != VehicleStatus.DISPONIBLE) {
                continue;
            }
            Client client = clients.get(created * 2);
            LocalDate start = today.plusDays(2 + created);
            LocalDate end = start.plusDays(6 + created * 3);
            long days = ChronoUnit.DAYS.between(start, end) + 1;
            Contract request = new Contract();
            request.setContractNumber(String.format("CTR-%d-%06d", start.getYear(), ++contractSeq));
            request.setClient(client);
            request.setVehicle(vehicle);
            request.setCreatedBy(client.getUserAccount() != null ? client.getUserAccount() : operator);
            request.setStartDate(start);
            request.setEndDate(end);
            request.setDailyRate(vehicle.getDailyRate());
            request.setTotalAmount(vehicle.getDailyRate().multiply(BigDecimal.valueOf(days)));
            request.setDepositAmount(vehicle.getDailyRate().multiply(BigDecimal.valueOf(3)));
            request.setBillingFrequency(BillingFrequency.UNICA);
            request.setStatus(ContractStatus.PENDIENTE);
            request.setNotes("Solicitud desde el portal del cliente");
            contractRepository.save(request);
            created++;
        }
    }

    private void seedStaff() {
        user("patricia.operaciones@fleetsync.com", "Patricia Huamán", "999222111", RoleCode.OPERADOR);
        user("miguel.flota@fleetsync.com", "Miguel Rojas", "999444333", RoleCode.OPERADOR);
        user("lucia.cobranzas@fleetsync.com", "Lucía Vargas", "999666555", RoleCode.FINANZAS);
    }

    private List<Client> seedClients() {
        String[][] people = {
                {"72145863", "Diego Flores Paredes", "diego.flores@mail.com", "986521347", "y"},
                {"70318452", "Valeria Castillo Ruiz", "valeria.castillo@mail.com", "975184236", "y"},
                {"46879213", "Renzo Mendoza Lazo", "renzo.mendoza@mail.com", "964738215", "y"},
                {"71592648", "Camila Gutiérrez Soto", "camila.gutierrez@mail.com", "953682741", "y"},
                {"43215789", "Andrés Chávez Pinto", "andres.chavez@mail.com", "942571836", "y"},
                {"75864123", "Fiorella Ríos Campos", "fiorella.rios@mail.com", "931468257", "y"},
                {"44987316", "Gonzalo Vega Morales", "gonzalo.vega@mail.com", "920357168", "y"},
                {"70245698", "Daniela Navarro Cruz", "daniela.navarro@mail.com", "989246175", "y"},
                {"48631275", "Sebastián Ramos Ortiz", "sebastian.ramos@mail.com", "978135264", null},
                {"72931846", "Lucero Espinoza Vera", "lucero.espinoza@mail.com", "967024153", null},
                {"45178632", "Martín Aguilar Rivas", "martin.aguilar@mail.com", "956913042", null},
                {"76412589", "Ximena Paredes León", "ximena.paredes@mail.com", "945802931", null},
                {"41896537", "Héctor Salazar Núñez", "hector.salazar@mail.com", "934791820", null},
                {"73658214", "Brenda Villanueva Díaz", "brenda.villanueva@mail.com", "923680719", null},
                {"47320965", "Óscar Medina Huerta", "oscar.medina@mail.com", "912579608", null},
                {"74183926", "Paola Cárdenas Benites", "paola.cardenas@mail.com", "981468597", null},
        };
        List<Client> clients = new ArrayList<>();
        for (String[] p : people) {
            if (p[4] != null) {
                user(p[2], p[1], p[3], RoleCode.CLIENTE);
            }
            clients.add(client(ClientType.PERSONA, DocumentType.DNI, p[0], p[1], p[2], p[3],
                    p[4] != null ? p[2] : null, "Q" + p[0]));
        }
        String[][] companies = {
                {"20512367894", "Constructora Andina S.A.C.", "flota@constructoraandina.pe", "014567890"},
                {"20498715632", "Distribuidora Lima Norte S.A.", "logistica@limanorte.pe", "015231478"},
                {"20601248753", "Minera Pucará S.A.A.", "transportes@minerapucara.pe", "016348921"},
                {"20456321987", "Clínica San Gabriel S.A.C.", "administracion@sangabriel.pe", "017452369"},
        };
        for (String[] c : companies) {
            clients.add(client(ClientType.EMPRESA, DocumentType.RUC, c[0], c[1], c[2], c[3], null, null));
        }
        clientRepository.findByDocumentTypeAndDocumentNumber(DocumentType.DNI, "41235678").ifPresent(clients::add);
        clientRepository.findByDocumentTypeAndDocumentNumber(DocumentType.DNI, "47712398").ifPresent(clients::add);
        return clients;
    }

    private List<Vehicle> seedVehicles() {
        VehicleSpec[] specs = {
                new VehicleSpec(MARKER_PLATE, "Toyota", "Corolla", "SEDAN", 2024, "Blanco", FuelType.HIBRIDO, Transmission.AUTOMATICA, "125.00"),
                new VehicleSpec("BXK-102", "Toyota", "Yaris", "HATCHBACK", 2023, "Azul", FuelType.GASOLINA, Transmission.MANUAL, "65.00"),
                new VehicleSpec("BXK-103", "Toyota", "Hilux", "PICKUP", 2023, "Blanco", FuelType.DIESEL, Transmission.MANUAL, "230.00"),
                new VehicleSpec("BXK-104", "Hyundai", "Tucson", "SUV", 2024, "Negro", FuelType.GASOLINA, Transmission.AUTOMATICA, "190.00"),
                new VehicleSpec("BXK-105", "Hyundai", "Accent", "SEDAN", 2022, "Gris", FuelType.GASOLINA, Transmission.MANUAL, "95.00"),
                new VehicleSpec("BXK-106", "Kia", "Rio", "HATCHBACK", 2024, "Rojo", FuelType.GASOLINA, Transmission.AUTOMATICA, "85.00"),
                new VehicleSpec("BXK-107", "Kia", "Sportage", "SUV", 2023, "Plata", FuelType.GASOLINA, Transmission.AUTOMATICA, "175.00"),
                new VehicleSpec("BXK-108", "Nissan", "Versa", "SEDAN", 2023, "Blanco", FuelType.GASOLINA, Transmission.AUTOMATICA, "105.00"),
                new VehicleSpec("BXK-109", "Nissan", "Frontier", "PICKUP", 2024, "Gris", FuelType.DIESEL, Transmission.MANUAL, "240.00"),
                new VehicleSpec("BXK-110", "Toyota", "Corolla", "SEDAN", 2022, "Plata", FuelType.GASOLINA, Transmission.AUTOMATICA, "115.00"),
                new VehicleSpec("BXK-111", "Hyundai", "Tucson", "SUV", 2023, "Blanco", FuelType.GASOLINA, Transmission.AUTOMATICA, "185.00"),
                new VehicleSpec("BXK-112", "Kia", "Rio", "HATCHBACK", 2023, "Negro", FuelType.GASOLINA, Transmission.MANUAL, "70.00"),
                new VehicleSpec("BXK-113", "Toyota", "Hilux", "PICKUP", 2024, "Rojo", FuelType.DIESEL, Transmission.AUTOMATICA, "250.00"),
                new VehicleSpec("BXK-114", "Nissan", "Versa", "SEDAN", 2024, "Azul", FuelType.GASOLINA, Transmission.MANUAL, "100.00"),
                new VehicleSpec("BXK-115", "Kia", "Sportage", "SUV", 2024, "Verde", FuelType.HIBRIDO, Transmission.AUTOMATICA, "195.00"),
        };
        List<Vehicle> vehicles = new ArrayList<>();
        for (VehicleSpec spec : specs) {
            var brand = brandRepository.findByNameIgnoreCase(spec.brand()).orElseThrow();
            Vehicle vehicle = new Vehicle();
            vehicle.setModel(modelRepository.findByBrandAndNameIgnoreCase(brand, spec.model()).orElseThrow());
            vehicle.setCategory(categoryRepository.findByCode(spec.category()).orElseThrow());
            vehicle.setPlate(spec.plate());
            vehicle.setManufactureYear((short) spec.year());
            vehicle.setColor(spec.color());
            vehicle.setFuelType(spec.fuel());
            vehicle.setTransmission(spec.transmission());
            vehicle.setMileageKm(4_000 + random.nextInt(30_000));
            vehicle.setDailyRate(new BigDecimal(spec.dailyRate()));
            vehicle.setStatus(VehicleStatus.DISPONIBLE);
            vehicles.add(vehicleRepository.save(vehicle));
        }
        return vehicles;
    }

    private VehicleStatus seedHistory(Vehicle vehicle, List<Client> clients, UserAccount operator,
            UserAccount finance, LocalDate today, boolean endsInWorkshop) {
        LocalDate start = today.minusDays(175 + random.nextInt(10));
        VehicleStatus status = VehicleStatus.DISPONIBLE;
        while (start.isBefore(today)) {
            int days = 4 + random.nextInt(24);
            LocalDate end = start.plusDays(days - 1);
            Client client = clients.get(random.nextInt(clients.size()));
            ContractStatus contractStatus;
            if (!end.isBefore(today)) {
                if (endsInWorkshop) {
                    break;
                }
                contractStatus = ContractStatus.ACTIVO;
            } else if (end.isAfter(today.minusDays(12)) && random.nextInt(6) == 0) {
                contractStatus = ContractStatus.VENCIDO;
            } else {
                contractStatus = random.nextInt(14) == 0 ? ContractStatus.CANCELADO : ContractStatus.COMPLETADO;
            }
            contract(vehicle, client, start, end, contractStatus, operator, finance, today);
            if (contractStatus == ContractStatus.ACTIVO || contractStatus == ContractStatus.VENCIDO) {
                status = VehicleStatus.ALQUILADO;
                break;
            }
            start = end.plusDays(1 + random.nextInt(9));
        }
        return status;
    }

    private void contract(Vehicle vehicle, Client client, LocalDate start, LocalDate end, ContractStatus status,
            UserAccount operator, UserAccount finance, LocalDate today) {
        long days = ChronoUnit.DAYS.between(start, end) + 1;
        BigDecimal total = vehicle.getDailyRate().multiply(BigDecimal.valueOf(days));
        Contract contract = new Contract();
        contract.setContractNumber(String.format("CTR-%d-%06d", start.getYear(), ++contractSeq));
        contract.setClient(client);
        contract.setVehicle(vehicle);
        contract.setCreatedBy(operator);
        contract.setStartDate(start);
        contract.setEndDate(end);
        contract.setDailyRate(vehicle.getDailyRate());
        contract.setTotalAmount(total);
        contract.setDepositAmount(vehicle.getDailyRate().multiply(BigDecimal.valueOf(3)));
        contract.setBillingFrequency(BillingFrequency.UNICA);
        contract.setStatus(status);
        contract.setApprovedAt(atLima(start.minusDays(1), 10));
        contract.setApprovedBy(operator);
        if (status == ContractStatus.CANCELADO) {
            contract.setCancellationReason("El cliente desistió antes de la entrega");
            contract.setCancelledAt(atLima(start.minusDays(1), 16));
            contractRepository.save(contract);
            return;
        }
        int startKm = vehicle.getMileageKm();
        int driven = (int) days * (70 + random.nextInt(160));
        if (status == ContractStatus.COMPLETADO) {
            contract.setActualReturnDate(random.nextInt(8) == 0 ? end.plusDays(1 + random.nextInt(2)) : end);
        }
        contractRepository.save(contract);

        inspection(contract, InspectionType.ENTREGA, startKm, atLima(start, 9), operator, false);
        if (status == ContractStatus.COMPLETADO) {
            vehicle.setMileageKm(startKm + driven);
            inspection(contract, InspectionType.DEVOLUCION, startKm + driven,
                    atLima(contract.getActualReturnDate(), 17), operator, random.nextInt(10) == 0);
        } else {
            vehicle.setMileageKm(startKm + (int) Math.min(driven,
                    ChronoUnit.DAYS.between(start, today) * 120));
        }
        if (client.getClientType() == ClientType.EMPRESA && status == ContractStatus.ACTIVO) {
            sla(contract, "DISPONIBILIDAD", "95.00", "5.00");
            sla(contract, "TIEMPO_REEMPLAZO", "24.00", "2.00");
        }
        invoiceFor(contract, total, start, end, status, finance, today);
    }

    private void invoiceFor(Contract contract, BigDecimal total, LocalDate start, LocalDate end,
            ContractStatus status, UserAccount finance, LocalDate today) {
        boolean company = contract.getClient().getClientType() == ClientType.EMPRESA;
        LocalDate due = start.plusDays(7);
        BigDecimal subtotal = total.divide(IGV, 2, RoundingMode.HALF_UP);
        Invoice invoice = new Invoice();
        invoice.setContract(contract);
        invoice.setDocumentType(company ? InvoiceDocumentType.FACTURA : InvoiceDocumentType.BOLETA);
        invoice.setSeries(company ? "F001" : "B001");
        invoice.setSequenceNumber(company ? ++facturaSeq : nextBoleta());
        invoice.setIssueDate(start);
        invoice.setDueDate(due);
        invoice.setBillingPeriodStart(start);
        invoice.setBillingPeriodEnd(end);
        invoice.setSubtotal(subtotal);
        invoice.setTaxAmount(total.subtract(subtotal));
        invoice.setTotalAmount(total);
        InvoiceItem item = new InvoiceItem();
        item.setItemType(InvoiceItemType.ALQUILER);
        item.setDescription("Alquiler " + contract.getVehicle().getModel().getBrand().getName() + " "
                + contract.getVehicle().getModel().getName() + " " + contract.getVehicle().getPlate() + " ("
                + (ChronoUnit.DAYS.between(start, end) + 1) + " días, sin IGV)");
        item.setQuantity(BigDecimal.ONE);
        item.setUnitPrice(subtotal);
        invoice.addItem(item);

        int roll = random.nextInt(100);
        BigDecimal paid;
        if (status == ContractStatus.COMPLETADO) {
            paid = roll < 96 ? total : roll < 98 ? half(total) : BigDecimal.ZERO;
        } else if (status == ContractStatus.VENCIDO) {
            paid = half(total);
        } else {
            paid = roll < 70 ? total : roll < 92 ? half(total) : BigDecimal.ZERO;
        }
        invoice.setStatus(InvoiceStatusRules.statusFor(InvoiceStatus.PENDIENTE, total, paid, due, today));
        invoiceRepository.save(invoice);

        if (paid.signum() > 0) {
            LocalDate paymentDate = start.plusDays(random.nextInt(6));
            if (paymentDate.isAfter(today)) {
                paymentDate = today;
            }
            payment(invoice, paid, paymentDate, finance);
        }
        if (invoice.getStatus() == InvoiceStatus.VENCIDA && random.nextBoolean()) {
            alertService.raise(new AlertRequest(AlertType.FACTURA_VENCIDA, AlertSeverity.ALTA,
                    "Factura " + invoice.getInvoiceNumber() + " vencida",
                    contract.getClient().getFullName() + " tiene un saldo vencido de S/ " + total.subtract(paid),
                    AlertTarget.invoice(invoice.getId()), due));
        }
    }

    private int nextBoleta() {
        boletaSeq++;
        if (boletaSeq == 870 || boletaSeq == 889) {
            boletaSeq++;
        }
        return boletaSeq;
    }

    private static BigDecimal half(BigDecimal total) {
        return total.divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }

    private void payment(Invoice invoice, BigDecimal amount, LocalDate date, UserAccount finance) {
        PaymentMethod[] methods = PaymentMethod.values();
        PaymentMethod method = methods[random.nextInt(methods.length)];
        Payment payment = new Payment();
        payment.setInvoice(invoice);
        payment.setAmount(amount);
        payment.setPaymentDate(date);
        payment.setPaymentMethod(method);
        payment.setReceiptNumber("REC-" + (++receiptSeq));
        if (method != PaymentMethod.EFECTIVO) {
            payment.setOperationReference("OP-" + (700_000 + random.nextInt(299_999)));
        }
        payment.setRegisteredBy(finance);
        paymentRepository.save(payment);
    }

    private void inspection(Contract contract, InspectionType type, int mileage, Instant at, UserAccount operator,
            boolean damages) {
        VehicleInspection inspection = new VehicleInspection();
        inspection.setContract(contract);
        inspection.setInspectionType(type);
        inspection.setMileageKm(mileage);
        inspection.setFuelLevelPct((short) (type == InspectionType.ENTREGA ? 100 : 60 + random.nextInt(41)));
        inspection.setExteriorCondition(damages ? "Rayón en la puerta trasera derecha" : "Sin observaciones");
        inspection.setInteriorCondition("Sin observaciones");
        inspection.setDamagesFound(damages);
        if (damages) {
            inspection.setDamagesDescription("Rayón superficial de 10 cm en la puerta trasera derecha");
        }
        inspection.setInspectedBy(operator);
        inspection.setInspectedAt(at);
        inspectionRepository.save(inspection);
    }

    private void sla(Contract contract, String metricCode, String threshold, String penalty) {
        var metric = slaMetricRepository.findByCode(metricCode).orElseThrow();
        ContractSla sla = new ContractSla();
        sla.setContract(contract);
        sla.setSlaMetric(metric);
        sla.setThresholdValue(new BigDecimal(threshold));
        sla.setMeasurementPeriod(MeasurementPeriod.MENSUAL);
        sla.setPenaltyPct(new BigDecimal(penalty));
        contractSlaRepository.save(sla);
    }

    private void maintenance(Vehicle vehicle, LocalDate scheduled, MaintenanceStatus status, MaintenanceType type,
            BigDecimal cost, String description, UserAccount operator) {
        if (maintenanceRepository.existsByVehicleAndScheduledDate(vehicle, scheduled)) {
            return;
        }
        MaintenanceRecord record = new MaintenanceRecord();
        record.setVehicle(vehicle);
        record.setMaintenanceType(type);
        record.setStatus(status);
        record.setScheduledDate(scheduled);
        if (status != MaintenanceStatus.PROGRAMADO) {
            record.setStartedAt(atLima(scheduled, 8));
        }
        if (status == MaintenanceStatus.COMPLETADO) {
            record.setCompletedAt(atLima(scheduled, 17));
            record.setCost(cost);
            record.setNextServiceKm(vehicle.getMileageKm() + 5000);
        }
        record.setMileageKm(vehicle.getMileageKm());
        record.setWorkshopName(WORKSHOPS[random.nextInt(WORKSHOPS.length)]);
        record.setDescription(description);
        record.setCreatedBy(operator);
        maintenanceRepository.save(record);
    }

    private void history(Vehicle vehicle, VehicleStatus status) {
        VehicleStatusHistory history = new VehicleStatusHistory();
        history.setVehicle(vehicle);
        history.setNewStatus(status);
        history.setReason("Carga de datos de demostración ampliada");
        statusHistoryRepository.save(history);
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

    private Client client(ClientType type, DocumentType documentType, String number, String fullName, String email,
            String phone, String accountEmail, String license) {
        return clientRepository.findByDocumentTypeAndDocumentNumber(documentType, number).orElseGet(() -> {
            Client client = new Client();
            client.setClientType(type);
            client.setDocumentType(documentType);
            client.setDocumentNumber(number);
            client.setFullName(fullName);
            client.setEmail(email);
            client.setPhone(phone);
            if (license != null) {
                client.setDriverLicenseNumber(license);
                client.setDriverLicenseExpiry(LocalDate.now(clock).plusYears(1 + random.nextInt(4)));
            }
            if (accountEmail != null) {
                client.setUserAccount(userRepository.findByEmailIgnoreCase(accountEmail).orElseThrow());
            }
            return clientRepository.save(client);
        });
    }

    private Instant atLima(LocalDate date, int hour) {
        return date.atTime(LocalTime.of(hour, 0)).atZone(properties.timezone()).toInstant();
    }
}
