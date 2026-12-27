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
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import com.reservas.api.support.TestData;

/** Name, colors and logo: edited in the panel, seen by everyone on the website of that company. */
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
class CompanyBrandTest {

    private static final String PROFILE = "/api/v1/admin/company/profile";
    private static final String LOGO = "/api/v1/admin/company/logo";

    private final MockMvc mvc;
    private final TestData data;
    private final JdbcTemplate jdbc;
    private final Path files;

    CompanyBrandTest(MockMvc mvc, TestData data, JdbcTemplate jdbc,
                     @Value("${app.storage.photos-dir}") String directory) {
        this.mvc = mvc;
        this.data = data;
        this.jdbc = jdbc;
        this.files = Path.of(directory);
    }

    private Long companyId;
    private AuthenticatedUser admin;

    @BeforeEach
    void setUp() {
        companyId = data.newCompany();
        admin = data.admin(companyId);
    }

    @Test
    void whatTheAdminSavesIsWhatVisitorsSee() throws Exception {
        Long otherId = data.newCompany();
        String slug = data.slugOf(companyId);

        save("  Traslados del Sur ", "#7C2D12", "#FDE68A").andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Traslados del Sur"));

        mvc.perform(get(PROFILE).with(as(admin))).andExpect(jsonPath("$.primaryColor").value("#7C2D12"))
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));
        visitorsSee(companyId).andExpect(jsonPath("$.name").value("Traslados del Sur"))
                .andExpect(jsonPath("$.secondaryColor").value("#FDE68A")).andExpect(jsonPath("$.slug").value(slug));
        visitorsSee(otherId).andExpect(jsonPath("$.primaryColor").value(nullValue()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"#FACC15", "#FFFFFF", "#93C5FD"})
    void rejectsAPrimaryColorNobodyCouldRead(String color) throws Exception {
        save("Empresa", color, "#000000").andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").value(containsString("más oscuro")));
    }

    @ParameterizedTest
    @ValueSource(strings = {"red", "#12345", "#1234567", "#12345G", "url(x)", ""})
    void rejectsWhatIsNotAColor(String color) throws Exception {
        save("Empresa", color, "#000000").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.primaryColor").exists());
        save("Empresa", "#000000", color).andExpect(status().isBadRequest());
    }

    @Test
    void theNameIsRequiredAndHasNoControlCharacters() throws Exception {
        save("  ", "#000000", "#000000").andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errors.name").exists());
        save("Una\\nEmpresa", "#000000", "#000000").andExpect(status().isBadRequest());
        save("a".repeat(121), "#000000", "#000000").andExpect(status().isBadRequest());
    }

    // ------------------------------------------------------------------ logo

    @Test
    void theLogoIsShrunkAndKeepsItsTransparency() throws Exception {
        String url = logoUrl(upload(png(1600, 800)).andExpect(status().isOk()));

        visitorsSee(companyId).andExpect(jsonPath("$.logoUrl").value(url));
        byte[] served = mvc.perform(get(url)).andExpect(status().isOk())
                .andExpect(header().string("Content-Type", "image/png"))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Cache-Control", containsString("immutable")))
                .andReturn().getResponse().getContentAsByteArray();
        BufferedImage image = ImageIO.read(new ByteArrayInputStream(served));
        assertThat(image.getWidth()).isEqualTo(512);
        assertThat(image.getHeight()).isEqualTo(256);
        assertThat(new Color(image.getRGB(0, 0), true).getAlpha()).isZero();
        assertThat(new Color(image.getRGB(256, 128), true)).isEqualTo(Color.RED);
    }

    @Test
    void aNewLogoHasANewAddressAndTheOldFileIsRemoved() throws Exception {
        String first = logoUrl(upload(png(40, 40)));
        String firstKey = logoKey();
        String second = logoUrl(upload(png(50, 50)));

        assertThat(second).isNotEqualTo(first);
        assertThat(files.resolve(firstKey)).doesNotExist();
        assertThat(files.resolve(logoKey())).exists();
        // A page still open with the old address gets the new logo, but does not keep it as the old one.
        mvc.perform(get(first)).andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "max-age=60, public"));

        String secondKey = logoKey();
        mvc.perform(delete(LOGO).with(as(admin)).with(csrf())).andExpect(status().isOk())
                .andExpect(jsonPath("$.logoUrl").value(nullValue()));
        assertThat(files.resolve(secondKey)).doesNotExist();
        mvc.perform(get(second)).andExpect(status().isNotFound());
        mvc.perform(delete(LOGO).with(as(admin)).with(csrf())).andExpect(status().isOk());
    }

    @Test
    void rejectsWhatIsNotAPhotoAndKeepsTheLogoThereWas() throws Exception {
        upload(png(40, 40));
        String key = logoKey();
        long stored = countFiles();
        byte[] svg = "<svg xmlns='http://www.w3.org/2000/svg'><script>alert(1)</script></svg>"
                .getBytes(StandardCharsets.UTF_8);
        byte[] fake = Arrays.copyOf(png(4, 4), 20);

        for (byte[] content : new byte[][] {svg, fake, new byte[0], new byte[2 * 1024 * 1024 + 1]}) {
            upload(content).andExpect(status().isUnprocessableContent());
        }

        assertThat(logoKey()).isEqualTo(key);
        assertThat(countFiles()).isEqualTo(stored);
    }

    @Test
    void eachCompanyOnlyChangesItsOwn() throws Exception {
        upload(png(40, 40));
        String key = logoKey();
        AuthenticatedUser stranger = data.admin(data.newCompany());

        mvc.perform(delete(LOGO).with(as(stranger)).with(csrf())).andExpect(status().isOk());

        assertThat(logoKey()).isEqualTo(key);
        assertThat(files.resolve(key)).exists();
    }

    @Test
    void needsASessionAndCsrf() throws Exception {
        mvc.perform(get(PROFILE)).andExpect(status().isUnauthorized());
        mvc.perform(delete(LOGO).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete(LOGO).with(as(admin))).andExpect(status().isForbidden());
        mvc.perform(multipart(HttpMethod.PUT, LOGO).file(new MockMultipartFile("logo", png(4, 4))).with(as(admin)))
                .andExpect(status().isForbidden());
    }

    // ------------------------------------------------------------------ helpers

    private ResultActions save(String name, String primary, String secondary) throws Exception {
        return mvc.perform(put(PROFILE).with(as(admin)).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"%s","primaryColor":"%s","secondaryColor":"%s"}""".formatted(name, primary, secondary)));
    }

    private ResultActions upload(byte[] content) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, LOGO)
                .file(new MockMultipartFile("logo", "logo.png", "image/png", content)).with(as(admin)).with(csrf()));
    }

    private ResultActions visitorsSee(Long id) throws Exception {
        return mvc.perform(get("/api/v1/public/companies/{slug}", data.slugOf(id))).andExpect(status().isOk());
    }

    private static String logoUrl(ResultActions result) throws Exception {
        return JsonPath.read(result.andReturn().getResponse().getContentAsString(), "$.logoUrl");
    }

    private String logoKey() {
        return jdbc.queryForObject("SELECT logo_key FROM company WHERE id = ?", String.class, companyId);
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
