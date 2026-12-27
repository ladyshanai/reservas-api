package com.reservas.api.core.company;

import static com.reservas.api.support.AuthHelper.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.reservas.api.TestcontainersConfiguration;
import com.reservas.api.common.security.AuthenticatedUser;
import com.reservas.api.core.offering.domain.Offering;
import com.reservas.api.support.TestData;

/** What a company writes and uploads for the home page of its website. All of it is optional. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class CompanyHomeTest {

    private static final String HOME = "/api/v1/admin/company/home";
    private static final String COVER = "/api/v1/admin/company/cover";
    private static final String DESCRIPTION = "/api/v1/admin/offerings/{id}/description";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final Path files;

    CompanyHomeTest(MockMvc mvc, TestData data, JdbcTemplate jdbc,
                    @Value("${app.storage.photos-dir}") String directory) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.files = Path.of(directory);
    }

    private Long companyId;
    private AuthenticatedUser admin;
    private Offering doorToDoor;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        admin = data.admin(companyId);
        doorToDoor = data.fixedPriceOffering(companyId);
    }

    @Test
    void aCompanyThatLoadedNothingHasNothing() throws Exception {
        mvc.perform(get(HOME).with(as(admin))).andExpect(status().isOk())
                .andExpect(jsonPath("$.tagline").value(nullValue()))
                .andExpect(jsonPath("$.terms").value(nullValue()))
                .andExpect(jsonPath("$.coverUrl").value(nullValue()));
        visitorsSee(companyId).andExpect(jsonPath("$.tagline").value(nullValue()))
                .andExpect(jsonPath("$.terms").value(nullValue()))
                .andExpect(jsonPath("$.coverUrl").value(nullValue()))
                .andExpect(jsonPath("$.offerings[0].description").value(nullValue()));
    }

    @Test
    void visitorsSeeTheTextsOfTheirCompanyAndOfNoOther() throws Exception {
        Long otherId = data.newCompany();
        data.fixedPriceOffering(otherId);

        save("  Viajá tranquilo ", "Una valija por persona.\\nMascotas, consultar.").andExpect(status().isOk())
                .andExpect(jsonPath("$.tagline").value("Viajá tranquilo"));
        describe(doorToDoor.getId(), " Te buscamos en tu casa. ").andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value("Te buscamos en tu casa."));

        visitorsSee(companyId).andExpect(jsonPath("$.tagline").value("Viajá tranquilo"))
                .andExpect(jsonPath("$.terms").value("Una valija por persona.\nMascotas, consultar."))
                .andExpect(jsonPath("$.offerings[0].description").value("Te buscamos en tu casa."));
        visitorsSee(otherId).andExpect(jsonPath("$.tagline").value(nullValue()))
                .andExpect(jsonPath("$.offerings[0].description").value(nullValue()));

        save("", " ").andExpect(jsonPath("$.tagline").value(nullValue()))
                .andExpect(jsonPath("$.terms").value(nullValue()));
        describe(doorToDoor.getId(), " ").andExpect(jsonPath("$.description").value(nullValue()));
    }

    /** What is dangerous is running it, not storing it: the answer is JSON and the pages never read it as HTML. */
    @Test
    void whatLooksLikeHtmlIsKeptAsText() throws Exception {
        save("<b>Hola</b>", "").andExpect(status().isOk()).andExpect(jsonPath("$.tagline").value("<b>Hola</b>"));
        visitorsSee(companyId).andExpect(header().string("Content-Type", containsString("application/json")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"));
    }

    @Test
    void rejectsTextsThatAreTooLongOrHaveControlCharacters() throws Exception {
        save("a".repeat(81), "").andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.tagline").exists());
        save("Una\\nfrase", "").andExpect(status().isBadRequest());
        save("", "a".repeat(1001)).andExpect(status().isBadRequest()).andExpect(jsonPath("$.errors.terms").exists());
        save("", "Una\\u0000linea").andExpect(status().isBadRequest());
        save("", "\\n".repeat(100_000)).andExpect(status().isBadRequest());
        describe(doorToDoor.getId(), "a".repeat(201)).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.description").exists());
        describe(doorToDoor.getId(), "Una\\nlinea").andExpect(status().isBadRequest());
    }

    @Test
    void aDisabledServiceCanBeDescribedButVisitorsDoNotSeeIt() throws Exception {
        jdbc.update("UPDATE offering SET status = 'DISABLED' WHERE id = ?", doorToDoor.getId());

        describe(doorToDoor.getId(), "Te buscamos en tu casa.").andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DISABLED"));

        visitorsSee(companyId).andExpect(jsonPath("$.offerings").isEmpty());
    }

    @Test
    void theServiceOfAnotherCompanyDoesNotExist() throws Exception {
        Offering foreign = data.fixedPriceOffering(data.newCompany());

        describe(foreign.getId(), "Ajeno").andExpect(status().isNotFound());

        assertThat(jdbc.queryForObject("SELECT description FROM offering WHERE id = ?", String.class,
                foreign.getId())).isNull();
    }

    // ------------------------------------------------------------------ image

    @Test
    void theImageIsServedAsASmallJpg() throws Exception {
        String url = coverUrl(upload(png(2560, 1440)).andExpect(status().isOk()));

        visitorsSee(companyId).andExpect(jsonPath("$.coverUrl").value(url)).andExpect(jsonPath("$.logoUrl")
                .value(nullValue()));
        byte[] served = mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/jpeg"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(served));
        assertThat(image.getWidth()).isEqualTo(1280);
        assertThat(image.getHeight()).isEqualTo(720);
        assertThat(new Color(image.getRGB(2, 2))).isEqualTo(Color.WHITE);
    }

    @Test
    void aNewImageRemovesTheOldFileAndItCanBeTakenOut() throws Exception {
        upload(png(40, 40));
        String firstKey = coverKey();
        String url = coverUrl(upload(png(50, 50)));
        String secondKey = coverKey();

        assertThat(files.resolve(firstKey)).doesNotExist();
        assertThat(files.resolve(secondKey)).exists();

        AuthenticatedUser stranger = data.admin(data.newCompany());
        mvc.perform(delete(COVER).with(as(stranger)).with(csrf())).andExpect(status().isOk());
        assertThat(coverKey()).isEqualTo(secondKey);

        mvc.perform(delete(COVER).with(as(admin)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.coverUrl").value(nullValue()));
        assertThat(files.resolve(secondKey)).doesNotExist();
        mvc.perform(get(url)).andExpect(status().isNotFound());
    }

    @Test
    void theTextsAndTheImageDoNotUndoEachOther() throws Exception {
        save("Viajá tranquilo", "Una valija.");
        upload(png(40, 40)).andExpect(jsonPath("$.tagline").value("Viajá tranquilo"));
        String key = coverKey();

        save("Otra frase", "").andExpect(jsonPath("$.coverUrl").value(containsString(key)));
    }

    @Test
    void rejectsWhatIsNotAPhotoAndKeepsTheImageThereWas() throws Exception {
        upload(png(40, 40));
        String key = coverKey();
        long stored = countFiles();
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] fake = Arrays.copyOf(png(4, 4), 20);

        for (byte[] content : new byte[][] {svg, fake, new byte[0], new byte[5 * 1024 * 1024 + 1]}) {
            upload(content).andExpect(status().isUnprocessableContent());
        }

        assertThat(coverKey()).isEqualTo(key);
        assertThat(countFiles()).isEqualTo(stored);
    }

    @Test
    void needsASessionAndCsrf() throws Exception {
        mvc.perform(get(HOME)).andExpect(status().isUnauthorized());
        mvc.perform(delete(COVER).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete(COVER).with(as(admin))).andExpect(status().isForbidden());
        mvc.perform(put(HOME).with(as(admin)).contentType(MediaType.APPLICATION_JSON).content("{}"))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions save(String tagline, String terms) throws Exception {
        return mvc.perform(put(HOME).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"tagline":"%s","terms":"%s"}""".formatted(tagline, terms)));
    }

    private ResultActions describe(Long offeringId, String description) throws Exception {
        return mvc.perform(put(DESCRIPTION, offeringId).with(as(admin)).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("""
                {"description":"%s"}""".formatted(description)));
    }

    private ResultActions upload(byte[] content) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, COVER)
                .file(new MockMultipartFile("cover", "cover.png", "image/png", content)).with(as(admin)).with(csrf()));
    }

    private ResultActions visitorsSee(Long id) throws Exception {
        return mvc.perform(get("/api/v1/public/companies/{slug}", data.slugOf(id))).andExpect(status().isOk());
    }

    private static String coverUrl(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.coverUrl");
    }

    private String coverKey() {
        return jdbc.queryForObject("SELECT cover_key FROM company WHERE id = ?", String.class, companyId);
    }

    private long countFiles() throws Exception {
        try (var stored = Files.list(files)) {
            return stored.count();
        }
    }

    /** Transparent, with a red square in the middle. */
    private static byte[] png(int width, int height) throws Exception {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        var graphics = image.createGraphics();
        graphics.setColor(Color.RED);
        graphics.fillRect(width / 4, height / 4, width / 2, height / 2);
        graphics.dispose();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        ImageIO.write(image, "png", output);
        return output.toByteArray();
    }
}
