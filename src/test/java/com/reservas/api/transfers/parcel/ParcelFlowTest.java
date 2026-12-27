package com.reservas.api.transfers.parcel;

import static com.reservas.api.support.AuthHelper.as;
import static com.reservas.api.support.PublicClient.codeOf;
import static com.reservas.api.support.PublicClient.customer;
import static com.reservas.api.support.PublicClient.longAt;
import static com.reservas.api.support.PublicClient.newPhone;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.core.slot.domain.Slot;
import com.reservas.api.support.PublicClient;
import com.reservas.api.support.TestData;
import com.reservas.api.support.TestImages;
import com.reservas.api.transfers.parcel.domain.Parcel;

/** Parcel life cycle without an account: request, photos, quote, answer, pick up and delivery, plus access rules. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class ParcelFlowTest {

    private final MockMvc mvc;
    private final TestData data;
    private final Clock clock;
    private final JdbcTemplate jdbc;

    ParcelFlowTest(MockMvc mvc, TestData data, Clock clock, JdbcTemplate jdbc) {
        this.mvc = mvc;
        this.data = data;
        this.clock = clock;
        this.jdbc = jdbc;
    }

    private Long companyId;
    private Slot slot;
    private PublicClient client;
    private String phone;
    private AuthenticatedUser admin;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        Offering doorToDoor = data.fixedPriceOffering(companyId);
        data.parcelOffering(companyId, doorToDoor);
        slot = data.slot(companyId, doorToDoor, LocalDate.now(clock).plusDays(7), 4);
        client = PublicClient.of(mvc, data.slugOf(companyId));
        phone = newPhone();
        admin = data.admin(companyId);
    }

    @Test
    void fullLifeCycleFromRequestToDelivery() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.kind").value("PARCEL"))
                .andExpect(jsonPath("$.booking.status").value("REQUESTED"))
                .andExpect(jsonPath("$.parcel.senderPhone").value("2475408616"))
                .andExpect(jsonPath("$.parcel.quotedPrice").doesNotExist());
        String code = codeOf(created);
        Long parcelId = data.parcelId(companyId, codeOf(created));
        upload(code, TestImages.png()).andExpect(status().isCreated()).andExpect(jsonPath("$.id").doesNotExist());
        Long photoId = photoOf(parcelId);

        mvc.perform(get("/api/v1/admin/parcels").param("status", "REQUESTED").with(as(admin)))
                .andExpect(jsonPath("$[0].parcel.id").value(parcelId))
                .andExpect(jsonPath("$[0].parcel.bookingCode").value(code))
                .andExpect(jsonPath("$[0].offeringName").value("Paquetería"))
                .andExpect(jsonPath("$[0].parcel.photoIds[0]").value(photoId))
                .andExpect(jsonPath("$[0].customer.name").value(PublicClient.NAME))
                .andExpect(jsonPath("$[0].customer.phone").value(phone));
        quote(parcelId, "8000.00").andExpect(status().isOk())
                .andExpect(jsonPath("$.parcel.status").value("QUOTED"));
        quote(parcelId, "7500.00").andExpect(jsonPath("$.parcel.quotedPrice").value(7500.00));

        client.open(code).andExpect(jsonPath("$.parcel.quotedPrice").value(7500.00));
        client.changeStatus(code, "CONFIRMED").andExpect(jsonPath("$.booking.status").value("CONFIRMED"));
        adminStatus(parcelId, "PICKED_UP").andExpect(jsonPath("$.parcel.status").value("PICKED_UP"));
        client.changeStatus(code, "CANCELLED").andExpect(status().isUnprocessableContent());
        adminStatus(parcelId, "COMPLETED").andExpect(jsonPath("$.parcel.status").value("COMPLETED"));

        client.read("/offerings/{id}/slots", slot.getOffering().getId())
                .andExpect(jsonPath("$[0].freeSeats").value(4)); // parcels never take seats
    }

    @Test
    void withoutDoorToDoorNoParcelsAreTaken() throws Exception {
        jdbc.update("UPDATE offering SET status = 'DISABLED' WHERE id = ?", slot.getOffering().getId());

        client.read("/parcel-slots").andExpect(status().isNotFound());
        request(parcelBody(slot.getId(), false, null)).andExpect(status().isNotFound());
    }

    @Test
    void theCompanyCancelsAConfirmedParcelUntilItIsPickedUp() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null));
        String code = codeOf(created);
        Long parcelId = data.parcelId(companyId, codeOf(created));
        String onlyConfirmed = "Solo se puede cancelar un envío confirmado que todavía no se retiró.";

        adminStatus(parcelId, "CANCELLED").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(onlyConfirmed));
        quote(parcelId, "5000").andExpect(status().isOk());
        client.changeStatus(code, "CONFIRMED").andExpect(status().isOk());
        mvc.perform(patch("/api/v1/admin/parcels/{id}", parcelId).with(as(data.admin(data.newCompany())))
                .with(csrf()).contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"CANCELLED\"}"))
                .andExpect(status().isNotFound());

        adminStatus(parcelId, "CANCELLED").andExpect(status().isOk())
                .andExpect(jsonPath("$.parcel.status").value("CANCELLED"));
        client.open(code).andExpect(jsonPath("$.booking.status").value("CANCELLED"));
        adminStatus(parcelId, "CANCELLED").andExpect(status().isUnprocessableContent());
        adminStatus(parcelId, "PICKED_UP").andExpect(status().isUnprocessableContent());
    }

    @Test
    void theCompanyClosesAConfirmedParcelThatWasNeverPickedUp() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null));
        String code = codeOf(created);
        Long parcelId = data.parcelId(companyId, codeOf(created));
        quote(parcelId, "5000").andExpect(status().isOk());
        client.changeStatus(code, "CONFIRMED").andExpect(status().isOk());
        LocalDate yesterday = LocalDate.now(clock).minusDays(1);
        jdbc.update("UPDATE slot SET slot_date = ? WHERE id = ?", yesterday, slot.getId());
        jdbc.update("UPDATE booking SET booking_date = ? WHERE slot_id = ?", yesterday, slot.getId());

        client.changeStatus(code, "CANCELLED").andExpect(status().isUnprocessableContent());
        adminStatus(parcelId, "CANCELLED").andExpect(status().isOk())
                .andExpect(jsonPath("$.parcel.status").value("CANCELLED"));
    }

    @Test
    void aPickedUpParcelCannotBeCancelled() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null));
        Long parcelId = data.parcelId(companyId, codeOf(created));
        quote(parcelId, "5000").andExpect(status().isOk());
        client.changeStatus(codeOf(created), "CONFIRMED").andExpect(status().isOk());
        adminStatus(parcelId, "PICKED_UP").andExpect(status().isOk());

        adminStatus(parcelId, "CANCELLED").andExpect(status().isUnprocessableContent());
    }

    @Test
    void invalidStepsAreRejected() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null));
        String code = codeOf(created);
        Long parcelId = data.parcelId(companyId, codeOf(created));

        client.changeStatus(code, "CONFIRMED")
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se puede aceptar una cotización pendiente."));
        adminStatus(parcelId, "COMPLETED").andExpect(status().isUnprocessableContent());
        client.changeStatus(code, "PICKED_UP").andExpect(status().isUnprocessableContent());

        quote(parcelId, "5000").andExpect(status().isOk());
        upload(code, TestImages.png())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se pueden agregar fotos mientras la solicitud está pendiente."));

        client.changeStatus(code, "REJECTED").andExpect(jsonPath("$.booking.status").value("REJECTED"));
        quote(parcelId, "6000").andExpect(status().isUnprocessableContent());
    }

    @Test
    void aCashEnvelopeMustDeclareItsAmount() throws Exception {
        request(parcelBody(slot.getId(), true, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Un sobre con dinero debe indicar el monto declarado."));
        request(parcelBody(slot.getId(), false, "1000"))
                .andExpect(status().isUnprocessableContent());
        request(parcelBody(slot.getId(), true, "150000.00"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.parcel.declaredAmount").value(150000.00));
    }

    @Test
    void aDepartedSlotDoesNotTakeParcels() throws Exception {
        Slot yesterday = data.slot(companyId, slot.getOffering(), LocalDate.now(clock).minusDays(1), 4);

        request(parcelBody(yesterday.getId(), false, null))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("La salida ya partió."));
    }

    @Test
    void fakeImagesAreRejectedAndTheLimitIsFive() throws Exception {
        String code = codeOf(request(parcelBody(slot.getId(), false, null)));
        byte[] exe = "MZ this program cannot be run in DOS mode".getBytes(StandardCharsets.ISO_8859_1);

        client.uploadPhoto(code, new MockMultipartFile("photo", "foto.jpg", "image/jpeg", exe))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Solo se aceptan fotos JPG o PNG."));

        for (int i = 0; i < 5; i++) {
            upload(code, TestImages.png()).andExpect(status().isCreated());
        }
        upload(code, TestImages.png())
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value("Se pueden subir hasta 5 fotos por paquete."));
    }

    @Test
    void storedPhotosHaveNoLocationData() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null));
        Long parcelId = data.parcelId(companyId, codeOf(created));
        upload(codeOf(created), TestImages.jpegWithMetadata()).andExpect(status().isCreated());
        Long photoId = photoOf(parcelId);

        byte[] stored = mvc.perform(get("/api/v1/admin/parcels/{p}/photos/{f}", parcelId, photoId).with(as(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("Cache-Control", "no-store, private"))
                .andReturn().getResponse().getContentAsByteArray();

        assertThat(new String(stored, StandardCharsets.ISO_8859_1)).doesNotContain(TestImages.GPS_MARKER);
    }

    @Test
    void onlyTheCustomerUploadsAndOnlyTheAdminSeesThePhotos() throws Exception {
        ResultActions created = request(parcelBody(slot.getId(), false, null));
        String code = codeOf(created);
        Long parcelId = data.parcelId(companyId, codeOf(created));
        upload(code, TestImages.png()).andExpect(status().isCreated());
        Long photoId = photoOf(parcelId);
        AuthenticatedUser otherAdmin = data.admin(data.newCompany());

        mvc.perform(get("/api/v1/admin/parcels/{p}/photos/{f}", parcelId, photoId).with(as(admin)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/admin/parcels/{p}/photos/{f}", parcelId, photoId))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/v1/admin/parcels/{p}/photos/{f}", parcelId, photoId).with(as(otherAdmin)))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/v1/admin/parcels/{p}", parcelId).with(as(otherAdmin)))
                .andExpect(status().isNotFound());

        PublicClient.of(mvc, data.slugOf(companyId)).uploadPhoto(code, photo(TestImages.png()))
                .andExpect(status().isNotFound());
        PublicClient.of(mvc, data.slugOf(data.newCompany())).uploadPhoto(code, photo(TestImages.png()))
                .andExpect(status().isNotFound());
    }

    @Test
    void aDoorToDoorBookingTakesNoPhotos() throws Exception {
        data.rate(companyId, slot.getOffering(), "15000.00", LocalDate.now(clock));
        String code = codeOf(client.send("/bookings", """
                {"slotId":%d,"seats":1,"originAddress":"Rojas","destinationAddress":"CABA",%s}
                """.formatted(slot.getId(), customer(phone))));

        upload(code, TestImages.png())
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.detail").value("La reserva no es un envío de paquete."));
    }

    @Test
    void invalidDataIsRejectedPerField() throws Exception {
        request("{\"cashEnvelope\":false,\"senderPhone\":\"abc\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.slotId").exists())
                .andExpect(jsonPath("$.errors.type").exists())
                .andExpect(jsonPath("$.errors.customer").exists())
                .andExpect(jsonPath("$.errors.senderPhone").value("El teléfono no es válido"));
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions request(String body) throws Exception {
        return client.send("/parcels", body);
    }

    private ResultActions upload(String code, byte[] image) throws Exception {
        return client.uploadPhoto(code, photo(image));
    }

    private Long photoOf(Long parcelId) throws Exception {
        return longAt(mvc.perform(get("/api/v1/admin/parcels/{id}", parcelId).with(as(admin))),
                "$.parcel.photoIds[0]");
    }

    private static MockMultipartFile photo(byte[] image) {
        return new MockMultipartFile("photo", "foto", "application/octet-stream", image);
    }

    private ResultActions quote(Long parcelId, String price) throws Exception {
        return mvc.perform(put("/api/v1/admin/parcels/{id}/quote", parcelId).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"price\":" + price + "}"));
    }

    private ResultActions adminStatus(Long parcelId, String status) throws Exception {
        return mvc.perform(patch("/api/v1/admin/parcels/{id}", parcelId).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"status\":\"" + status + "\"}"));
    }

    private String parcelBody(Long slotId, boolean cashEnvelope, String declaredAmount) {
        return """
                {"slotId":%d,"type":"SHIPMENT","originAddress":"Av. Siempreviva 742, Rojas",
                 "destinationAddress":"Florida 100, CABA","description":"Caja con repuestos",
                 "size":"SMALL","cashEnvelope":%s,"declaredAmount":%s,
                 "senderName":"Ana","senderPhone":"2475 40-8616",
                 "recipientName":"Luis","recipientPhone":"11 5555-0000",%s}
                """.formatted(slotId, cashEnvelope, declaredAmount, customer(phone));
    }
}
