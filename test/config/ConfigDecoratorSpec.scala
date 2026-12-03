/*
 * Copyright 2024 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package config

import play.api.Configuration
import testUtils.BaseSpec
import uk.gov.hmrc.domain.SaUtrGenerator
import uk.gov.hmrc.play.bootstrap.config.ServicesConfig

import java.net.{MalformedURLException, URL}
import java.time.LocalDateTime

class ConfigDecoratorSpec extends BaseSpec {
  val saUtr: String = new SaUtrGenerator().nextSaUtr.utr

  "Converting urls to sso" must {
    "return a properly encoded sso url when calling transformUrlForSso" in {
      config.transformUrlForSso(new URL("http://example.com/some/path?key=val")) mustBe
        "http://localhost:9553/bas-gateway/ssoout/non-digital?continue=http%3A%2F%2Fexample.com%2Fsome%2Fpath%3Fkey%3Dval"
    }

    "return a properly formatted sa302 url when calling sa302Url" in {
      config.sa302Url(saUtr, "1516") mustBe
        s"/self-assessment-file/1516/ind/$saUtr/return/viewYourCalculation/reviewYourFullCalculation"
    }

    "return a properly formatted SA Account Summary Url url when calling ssoToSaAccountSummaryUrl" in {
      config.ssoToSaAccountSummaryUrl(saUtr, "1516") mustBe
        s"http://localhost:9553/bas-gateway/ssoout/non-digital?continue=http%3A%2F%2Flocalhost%3A9237%2Fself-assessment%2Find%2F$saUtr%2Ftaxreturn%2F1516%2Foptions"
    }
  }

  "Calling toPortalUrl" must {

    trait LocalSetup {

      def portalBaseUrlToTest: Option[String]

      lazy val configDecorator: ConfigDecorator =
        new ConfigDecorator(inject[Configuration], inject[ServicesConfig]) {
          override lazy val portalBaseUrl: String = portalBaseUrlToTest.getOrElse("")
        }
    }

    "return a URL if portalBaseUrl is present and fully qualified" in new LocalSetup {

      val portalBaseUrlToTest: Option[String] = Some("http://portal.service")

      configDecorator.toPortalUrl("/some/path").toString mustBe "http://portal.service/some/path"
    }

    "fail with a MalformedURLException if portalBaseUrl is not present" in new LocalSetup {

      val portalBaseUrlToTest: Option[Nothing] = None

      a[MalformedURLException] must be thrownBy
        configDecorator.toPortalUrl("/some/path")
    }

    "fail with a MalformedURLException if portalBaseUrl is not fully qualified" in new LocalSetup {

      val portalBaseUrlToTest: Option[String] = Some("/")

      a[MalformedURLException] must be thrownBy
        configDecorator.toPortalUrl("/some/path")
    }

    "fail with a MalformedURLException if portalBaseUrl is protocol-relative" in new LocalSetup {

      val portalBaseUrlToTest: Option[String] = Some("//portal.service")

      a[MalformedURLException] must be thrownBy
        configDecorator.toPortalUrl("/some/path")
    }

  }

  "ptapHomepageNinoRolloutLastNumericDigits" must {

    "return the configured list of digits" in {
      val appLocal = localGuiceApplicationBuilder(
        extraConfigValues = Map(
          "feature.ptap-homepage.nino-rollout.last-numeric-digits" -> Seq(5, 6, 7, 8, 9)
        )
      ).build()

      val configDecorator = appLocal.injector.instanceOf[ConfigDecorator]

      configDecorator.ptapHomepageNinoRolloutLastNumericDigits mustBe Seq(5, 6, 7, 8, 9)
    }

    "return all digits from the default application config" in {
      config.ptapHomepageNinoRolloutLastNumericDigits mustBe Seq(0, 1, 2, 3, 4, 5, 6, 7, 8, 9)
    }

    "return an empty sequence when the key is not configured" in {
      val configDecorator = new ConfigDecorator(
        Configuration(
          "mongodb.encryption.enabled" -> false,
          "paye.to.pega.redirect.list" -> Seq.empty[Int],
          "paye.to.pega.redirect.url"  -> ""
        ),
        mock[ServicesConfig]
      )

      configDecorator.ptapHomepageNinoRolloutLastNumericDigits mustBe Seq.empty
    }

  }

  "shutterPageSections" must {

    "read the outage periods and affected services from the default application config" in {
      val sections = config.shutterPageSections

      sections.map(_.serviceMessageKeys.size) mustBe Seq(13, 3)
      sections.head.heading("en") must startWith("Services unavailable or disrupted from approximately 8:05am")
      sections.head.heading("cy") must startWith("Ni fydd pob gwasanaeth ar gael rhwng 8:05am")
      sections(1).serviceMessageKeys mustBe Seq(
        "alertBannerShuttering.childBenefit",
        "alertBannerShuttering.taxCalculations",
        "alertBannerShuttering.p800OnlinePayments"
      )
    }

    "use empty values for a section with no heading or services" in {
      val appLocal = localGuiceApplicationBuilder(
        extraConfigValues = Map("feature.alert-shuttering.page.sections" -> Seq(Map.empty[String, String]))
      ).build()

      appLocal.injector.instanceOf[ConfigDecorator].shutterPageSections mustBe Seq(
        ShutterPageSection("", "", Seq.empty)
      )
    }

    "return no sections when none are configured" in {
      val configWithoutSections =
        Configuration(inject[Configuration].underlying.withoutPath("feature.alert-shuttering.page.sections"))

      new ConfigDecorator(configWithoutSections, inject[ServicesConfig]).shutterPageSections mustBe empty
    }
  }

  "saPeakBannerStart and saPeakBannerEnd" must {

    "read the agreed display period from the default application config" in {
      config.saPeakBannerStart mustBe LocalDateTime.of(2026, 12, 1, 7, 0)
      config.saPeakBannerEnd mustBe LocalDateTime.of(2027, 2, 1, 0, 0)
    }

    "read overridden dates from config" in {
      val overriddenConfig = Configuration(
        "feature.sa-peak-banner.start" -> "2027-12-01T07:00:00",
        "feature.sa-peak-banner.end"   -> "2028-02-01T00:00:00"
      ).withFallback(inject[Configuration])

      val configDecorator = new ConfigDecorator(overriddenConfig, inject[ServicesConfig])
      configDecorator.saPeakBannerStart mustBe LocalDateTime.of(2027, 12, 1, 7, 0)
      configDecorator.saPeakBannerEnd mustBe LocalDateTime.of(2028, 2, 1, 0, 0)
    }
  }

  "ShutterBanner.splitAtLink" must {

    "split the paragraph around the {link} marker" in {
      ShutterBanner.splitAtLink("{link} on Saturday 28 November.") mustBe Some(("", " on Saturday 28 November."))
      ShutterBanner.splitAtLink("Before {link} after") mustBe Some(("Before ", " after"))
    }

    "return None when there is no {link} marker" in {
      ShutterBanner.splitAtLink("A number of services will be unavailable.") mustBe None
    }
  }
}
