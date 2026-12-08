/*
 * Copyright 2025 HM Revenue & Customs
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

package util

import cats.data.EitherT
import connectors.PreferencesFrontendConnector
import controllers.auth.requests.UserRequest
import models.admin.{AlertBannerPaperlessStatusToggle, HomePageChangesBannerToggle, PeakDemandBannerToggle, SaPeakBannerToggle, ShowPlannedOutageBannerToggle, VoluntaryContributionsAlertToggle}
import models.{PaperlessMessagesStatus, PaperlessStatusBounced, PaperlessStatusNewCustomer, PaperlessStatusNoEmail, PaperlessStatusOptIn, PaperlessStatusOptOut, PaperlessStatusReopt, PaperlessStatusReoptModified, PaperlessStatusUnverified}
import org.mockito.ArgumentMatchers
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{reset, when}
import org.scalatest.concurrent.IntegrationPatience
import play.api.Application
import play.api.i18n.{Lang, Messages, MessagesApi, MessagesImpl}
import play.api.inject.bind
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import testUtils.Fixtures.{buildFakeAddress, buildPersonDetailsWithPersonalAndCorrespondenceAddress}
import testUtils.{BaseSpec, UserRequestFixture}
import uk.gov.hmrc.http.UpstreamErrorResponse
import uk.gov.hmrc.mongoFeatureToggles.model.FeatureFlag
import views.html.components.alertBanner.paperlessStatus.*
import views.html.components.alertBanner.{addressFixBanner, newHomePageChangesBanner, peakDemandBanner, saPeakBanner, shutteringBanner, voluntaryContributionsAlertView}

import java.time.{Clock, LocalDateTime, ZoneId}
import scala.concurrent.Future

class AlertBannerHelperSpec extends BaseSpec with IntegrationPatience {

  lazy val mockPreferencesFrontendConnector: PreferencesFrontendConnector = mock[PreferencesFrontendConnector]
  implicit val userRequest: UserRequest[AnyContentAsEmpty.type]           =
    UserRequestFixture.buildUserRequest(request = FakeRequest().withSession("sessionId" -> "FAKE_SESSION_ID"))

  override def beforeEach(): Unit = {
    super.beforeEach()
    reset(mockPreferencesFrontendConnector)

    when(mockFeatureFlagService.get(ArgumentMatchers.eq(AlertBannerPaperlessStatusToggle)))
      .thenReturn(Future.successful(FeatureFlag(AlertBannerPaperlessStatusToggle, isEnabled = true)))

    when(mockFeatureFlagService.get(PeakDemandBannerToggle))
      .thenReturn(Future.successful(FeatureFlag(PeakDemandBannerToggle, isEnabled = false)))

    when(mockFeatureFlagService.get(ShowPlannedOutageBannerToggle))
      .thenReturn(Future.successful(FeatureFlag(ShowPlannedOutageBannerToggle, isEnabled = false)))

    when(mockFeatureFlagService.get(HomePageChangesBannerToggle))
      .thenReturn(Future.successful(FeatureFlag(HomePageChangesBannerToggle, isEnabled = false)))

    when(mockFeatureFlagService.get(SaPeakBannerToggle))
      .thenReturn(Future.successful(FeatureFlag(SaPeakBannerToggle, isEnabled = false)))
  }

  override lazy val app: Application = localGuiceApplicationBuilder()
    .configure(
      "feature.homepage-update-banner.paragraph.en"        -> "Updated homepage. {news} and {feedback}.",
      "feature.homepage-update-banner.newsLinkText.en"     -> "Read the changes",
      "feature.homepage-update-banner.feedbackLinkText.en" -> "share your feedback",
      "feature.homepage-update-banner.paragraph.cy"        -> "Hafan wedi diweddaru. {feedback} a {news}.",
      "feature.homepage-update-banner.newsLinkText.cy"     -> "Dysgwch beth sydd wedi newid",
      "feature.homepage-update-banner.feedbackLinkText.cy" -> "rhowch eich adborth"
    )
    .overrides(
      bind[PreferencesFrontendConnector].toInstance(mockPreferencesFrontendConnector)
    )
    .build()

  override lazy val messagesApi: MessagesApi                      = app.injector.instanceOf[MessagesApi]
  implicit lazy val messages: Messages                            = MessagesImpl(Lang("en"), messagesApi)
  lazy val alertBannerHelper: AlertBannerHelper                   = app.injector.instanceOf[AlertBannerHelper]
  lazy val bouncedEmailView: bouncedEmail                         = app.injector.instanceOf[bouncedEmail]
  lazy val unverifiedEmailView: unverifiedEmail                   = app.injector.instanceOf[unverifiedEmail]
  lazy val peakDemandBannerView: peakDemandBanner                 = app.injector.instanceOf[peakDemandBanner]
  lazy val addressFixBannerView: addressFixBanner                 = app.injector.instanceOf[addressFixBanner]
  lazy val shutteringBannerView: shutteringBanner                 = app.injector.instanceOf[shutteringBanner]
  lazy val newHomePageChangesBannerView: newHomePageChangesBanner = app.injector.instanceOf[newHomePageChangesBanner]
  lazy val saPeakBannerView: saPeakBanner                         = app.injector.instanceOf[saPeakBanner]

  lazy val voluntaryContributionsAlertView: voluntaryContributionsAlertView =
    app.injector.instanceOf[voluntaryContributionsAlertView]

  "AlertBannerHelper.getContent" must {
    "return shuttering banner content" in {
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusOptIn(): PaperlessMessagesStatus)
      )

      when(mockFeatureFlagService.get(ShowPlannedOutageBannerToggle))
        .thenReturn(Future.successful(FeatureFlag(ShowPlannedOutageBannerToggle, isEnabled = true)))

      val result = alertBannerHelper.getContent(None).futureValue

      result mustBe Some(shutteringBannerView())
    }

    "return peak demand banner content" in {
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusOptIn(): PaperlessMessagesStatus)
      )

      when(mockFeatureFlagService.get(PeakDemandBannerToggle))
        .thenReturn(Future.successful(FeatureFlag(PeakDemandBannerToggle, isEnabled = true)))

      val result = alertBannerHelper.getContent(None).futureValue

      result mustBe Some(peakDemandBannerView())
    }

    "return address error content" in {
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusOptIn(): PaperlessMessagesStatus)
      )

      val personDetails = Some(
        buildPersonDetailsWithPersonalAndCorrespondenceAddress.copy(address =
          Some(buildFakeAddress.copy(country = Some("ABROAD - NOT KNOWN")))
        )
      )

      val result = alertBannerHelper.getContent(personDetails).futureValue

      result mustBe Some(addressFixBannerView())
    }

    "return bounce email content " in {
      val link = "/link"
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusBounced(link): PaperlessMessagesStatus)
      )

      val result = alertBannerHelper.getContent(None).futureValue

      result mustBe Some(bouncedEmailView(link))
    }

    "return verify email content " in {
      val link = "/link"
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusUnverified(link): PaperlessMessagesStatus)
      )

      val result = alertBannerHelper.getContent(None).futureValue

      result mustBe Some(unverifiedEmailView(link))
    }

    "return address new home page changes banner content" in {
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusOptIn(): PaperlessMessagesStatus)
      )

      when(mockFeatureFlagService.get(HomePageChangesBannerToggle))
        .thenReturn(Future.successful(FeatureFlag(HomePageChangesBannerToggle, isEnabled = true)))

      val result = alertBannerHelper.getContent(None).futureValue

      result mustBe Some(newHomePageChangesBannerView())

      val redesignedBanner = alertBannerHelper.getContent(None, isRedesign = true).futureValue.get.body
      redesignedBanner must include("/personal-account/improving-your-personal-tax-account")
      redesignedBanner must include("/contact/beta-feedback?service=PTA&amp;referrerUrl=")
      redesignedBanner must include("share your feedback")
      redesignedBanner must include("Read the changes")

      val welshBanner = newHomePageChangesBannerView(isRedesign = true)(MessagesImpl(Lang("cy"), messagesApi)).body
      welshBanner                                must include("Hafan wedi diweddaru.")
      welshBanner.indexOf("rhowch eich adborth") must be < welshBanner.indexOf("Dysgwch beth sydd wedi newid")
    }

    "return None " when
      List(
        PaperlessStatusNewCustomer(),
        PaperlessStatusReopt(),
        PaperlessStatusReoptModified(),
        PaperlessStatusOptOut(),
        PaperlessStatusOptIn(),
        PaperlessStatusNoEmail()
      ).foreach { paperlessStatusResponse =>
        s"paperless status is $paperlessStatusResponse" in {
          when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
            EitherT.rightT[Future, UpstreamErrorResponse](paperlessStatusResponse: PaperlessMessagesStatus)
          )

          val result = alertBannerHelper.getContent(None).futureValue

          result mustBe None
        }
      }
  }

  "AlertBannerHelper.getContent for the Self Assessment peak banner" must {
    val ukZone = ZoneId.of("Europe/London")

    // The clock is deliberately in UTC so the helper's conversion to UK time is exercised
    def helperAtUkTime(ukDateTime: String): AlertBannerHelper =
      new AlertBannerHelper(
        mockPreferencesFrontendConnector,
        mockFeatureFlagService,
        bouncedEmailView,
        unverifiedEmailView,
        voluntaryContributionsAlertView,
        peakDemandBannerView,
        addressFixBannerView,
        shutteringBannerView,
        newHomePageChangesBannerView,
        saPeakBannerView,
        config,
        Clock.fixed(LocalDateTime.parse(ukDateTime).atZone(ukZone).toInstant, ZoneId.of("UTC"))
      )

    def stubPaperlessOptIn(): Unit =
      when(mockPreferencesFrontendConnector.getPaperlessStatus(any(), any())(any())).thenReturn(
        EitherT.rightT[Future, UpstreamErrorResponse](PaperlessStatusOptIn(): PaperlessMessagesStatus)
      )

    def enableSaPeakToggle(): Unit =
      when(mockFeatureFlagService.get(SaPeakBannerToggle))
        .thenReturn(Future.successful(FeatureFlag(SaPeakBannerToggle, isEnabled = true)))

    List(
      "2026-12-01T07:00:00",
      "2026-12-25T12:00:00",
      "2027-01-31T23:59:59"
    ).foreach { ukDateTime =>
      s"return the SA peak banner at $ukDateTime UK time" in {
        stubPaperlessOptIn()
        enableSaPeakToggle()

        val result = helperAtUkTime(ukDateTime).getContent(None).futureValue

        result mustBe Some(saPeakBannerView())
      }
    }

    List(
      "2026-11-30T23:59:59",
      "2026-12-01T06:59:59",
      "2027-02-01T00:00:00",
      "2027-03-01T09:00:00"
    ).foreach { ukDateTime =>
      s"return None at $ukDateTime UK time" in {
        stubPaperlessOptIn()
        enableSaPeakToggle()

        val result = helperAtUkTime(ukDateTime).getContent(None).futureValue

        result mustBe None
      }
    }

    "return None within the display period when the toggle is disabled" in {
      stubPaperlessOptIn()

      val result = helperAtUkTime("2026-12-15T10:00:00").getContent(None).futureValue

      result mustBe None
    }

    "show the agreed English wording" in {
      stubPaperlessOptIn()
      enableSaPeakToggle()

      val result = helperAtUkTime("2026-12-15T10:00:00").getContent(None).futureValue

      result.map(_.toString).getOrElse("") must include(
        "Self Assessment: file your tax return and pay any tax due by 31 January 2027."
      )
    }

    "show the agreed Welsh wording" in {
      stubPaperlessOptIn()
      enableSaPeakToggle()
      val welshMessages: Messages = MessagesImpl(Lang("cy"), messagesApi)

      val result = helperAtUkTime("2026-12-15T10:00:00").getContent(None)(userRequest, ec, welshMessages).futureValue

      result.map(_.toString).getOrElse("") must include(
        "Hunanasesiad: cyflwynwch eich Ffurflen Dreth a thalu unrhyw dreth sydd arnoch erbyn 31 Ionawr 2027."
      )
    }

    "give the shuttering banner priority over the SA peak banner" in {
      stubPaperlessOptIn()
      enableSaPeakToggle()
      when(mockFeatureFlagService.get(ShowPlannedOutageBannerToggle))
        .thenReturn(Future.successful(FeatureFlag(ShowPlannedOutageBannerToggle, isEnabled = true)))

      val result = helperAtUkTime("2026-12-15T10:00:00").getContent(None).futureValue

      result mustBe Some(shutteringBannerView())
    }

    "give the home page changes banner priority over the SA peak banner" in {
      stubPaperlessOptIn()
      enableSaPeakToggle()
      when(mockFeatureFlagService.get(HomePageChangesBannerToggle))
        .thenReturn(Future.successful(FeatureFlag(HomePageChangesBannerToggle, isEnabled = true)))

      val result = helperAtUkTime("2026-12-15T10:00:00").getContent(None).futureValue

      result mustBe Some(newHomePageChangesBannerView())
    }
  }

  "AlertBannerHelper.getVoluntaryContributionsAlertBannerContent" must {
    "return the voluntary contributions alert banner when the feature flag is enabled" in {
      when(mockFeatureFlagService.get(ArgumentMatchers.eq(VoluntaryContributionsAlertToggle)))
        .thenReturn(Future.successful(FeatureFlag(VoluntaryContributionsAlertToggle, isEnabled = true)))

      val result = alertBannerHelper.getVoluntaryContributionsAlertBannerContent.futureValue

      result mustBe Some(voluntaryContributionsAlertView())
    }

    "return None when the voluntary contributions alert feature flag is disabled" in {
      when(mockFeatureFlagService.get(ArgumentMatchers.eq(VoluntaryContributionsAlertToggle)))
        .thenReturn(Future.successful(FeatureFlag(VoluntaryContributionsAlertToggle, isEnabled = false)))

      val result = alertBannerHelper.getVoluntaryContributionsAlertBannerContent.futureValue

      result mustBe None
    }
  }
}
