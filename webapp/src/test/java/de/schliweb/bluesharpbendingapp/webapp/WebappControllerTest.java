/*
 * Copyright (c) 2023 Christian Kierdorf
 *
 * Permission is hereby granted, free of charge, to any person obtaining a
 * copy of this software and associated documentation files (the "Software"),
 * to deal in the Software without restriction, including without limitation
 * the rights to use, copy, modify, merge, publish, distribute, sublicense, and/or
 * sell copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND,
 * EXPRESS OR IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES
 * OF MERCHANTABILITY, FITNESS FOR A PARTICULAR PURPOSE AND
 * NONINFRINGEMENT. IN NO EVENT SHALL THE AUTHORS OR COPYRIGHT
 * HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER LIABILITY,
 * WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING
 * FROM, OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR
 * OTHER DEALINGS IN THE SOFTWARE.
 *
 */
package de.schliweb.bluesharpbendingapp.webapp;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;

import de.schliweb.bluesharpbendingapp.utils.Manual;
import java.util.Locale;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.env.Environment;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

/**
 * Test class for {@link WebappController}. This class tests the functionality of the
 * WebappController, focusing on the endpoints it provides and their expected responses.
 */
public class WebappControllerTest {

  private MockMvc mockMvc;

  private Environment environment;

  /** Sets up the test environment before each test. */
  @BeforeEach
  public void setUp() {
    environment = mock(Environment.class);
    WebappController controller = new WebappController();
    ReflectionTestUtils.setField(controller, "environment", environment);
    mockMvc = MockMvcBuilders.standaloneSetup(controller).build();
  }

  /**
   * Tests that the /download/version.txt endpoint returns the correct version from the application
   * properties.
   *
   * @throws Exception if an error occurs during the test
   */
  @Test
  public void testGetVersion() throws Exception {
    // Arrange
    String expectedVersion = "1.0.0";
    when(environment.getProperty("spring.application.version")).thenReturn(expectedVersion);

    // Act & Assert
    mockMvc
        .perform(get("/download/version.txt"))
        .andExpect(status().isOk())
        .andExpect(content().string(expectedVersion));
  }

  @Test
  public void theGuideIsTheHelpOfTheAppsInTheLanguageOfTheRequest() throws Exception {
    mockMvc
        .perform(get("/doc.html").locale(Locale.GERMAN))
        .andExpect(status().isOk())
        .andExpect(view().name("doc"))
        .andExpect(model().attribute("helpTitle", "Let's Bend Hilfe"))
        .andExpect(model().attribute("helpContent", containsString("<h2>Erste Schritte</h2>")));
  }

  @Test
  public void theOldAddressOfTheGuideStillLeadsToIt() throws Exception {
    mockMvc
        .perform(get("/user-guide").locale(Locale.ENGLISH))
        .andExpect(status().isOk())
        .andExpect(model().attribute("helpTitle", "Let's Bend Help"));
  }

  @Test
  public void aLanguageWithoutHelpGetsTheEnglishOne() {
    assertEquals("Let's Bend Help", WebappController.manual(Manual.HELP, "xx").title());
  }

  @Test
  public void thePrivacyPageShowsThePolicyOfTheAppsWithItsAddressesAsLinks() throws Exception {
    mockMvc
        .perform(get("/datenschutz.html").locale(Locale.GERMAN))
        .andExpect(status().isOk())
        .andExpect(view().name("datenschutz"))
        .andExpect(
            model().attribute("appsPrivacyTitle", "Datenschutzerklärung der Let's-Bend-Apps"))
        .andExpect(
            model()
                .attribute(
                    "appsPrivacyContent",
                    containsString("<a href=\"https://policies.google.com/privacy\">")));
  }
}
