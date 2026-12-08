/*
 * Copyright 2026 HM Revenue & Customs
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

package services

import config.ConfigDecorator
import controllers.auth.requests.UserRequest
import models.*
import models.admin.ShowTaxCalcTileToggle
import models.admin.ViewAndChangeLinkUpdateToggle
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{reset, times, verify, when}
import play.api.i18n.{Lang, Messages, MessagesImpl}
import play.api.mvc.AnyContent
import play.api.test.FakeRequest
import testUtils.BaseSpec
import uk.gov.hmrc.auth.core.{ConfidenceLevel, Enrolment}
import uk.gov.hmrc.auth.core.retrieve.Credentials
import uk.gov.hmrc.domain.SaUtr
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.mongoFeatureToggles.model.FeatureFlag
import uk.gov.hmrc.mongoFeatureToggles.services.FeatureFlagService
import uk.gov.hmrc.sca.models.TrustedHelper
import uk.gov.hmrc.time.TaxYear

import scala.concurrent.Future

class HomePageServicesProviderSpec extends BaseSpec {

  private val mockConfigDecorator: ConfigDecorator       = mock[ConfigDecorator]
  private val mockFeatureFlagService: FeatureFlagService = mock[FeatureFlagService]
  private val mockFandFService: FandFService             = mock[FandFService]
  private val mockTaiService: TaiService                 = mock[TaiService]
  private val mockLeppService: LeppService               = mock[LeppService]

  private lazy val service =
    new HomePageServicesProvider(
      mockConfigDecorator,
      mockFeatureFlagService,
      mockFandFService,
      mockTaiService,
      mockLeppService
    )

  implicit lazy val messages: Messages = MessagesImpl(Lang("en"), messagesApi)

  private def buildRequest(
    saUserType: SelfAssessmentUserType = NonFilerSelfAssessmentUser,
    trustedHelper: Option[TrustedHelper] = None,
    hasMtdItsaEnrolment: Boolean = false
  ): UserRequest[AnyContent] =
    UserRequest(
      authNino = generatedNino,
      saUserType = saUserType,
      credentials = Credentials("credId", "GovernmentGateway"),
      confidenceLevel = ConfidenceLevel.L200,
      trustedHelper = trustedHelper,
      enrolments = if (hasMtdItsaEnrolment) Set(Enrolment("HMRC-MTD-IT")) else Set.empty,
      profile = None,
      breadcrumb = None,
      request = FakeRequest(),
      userAnswers = UserAnswers.empty
    )

  private def stubLinkUpdate(enabled: Boolean): Unit =
    when(mockFeatureFlagService.get(eqTo(ViewAndChangeLinkUpdateToggle)))
      .thenReturn(Future.successful(FeatureFlag(ViewAndChangeLinkUpdateToggle, isEnabled = enabled)))

  override def beforeEach(): Unit = {
    super.beforeEach()
    reset(mockConfigDecorator)
    reset(mockFeatureFlagService)
    reset(mockFandFService)
    reset(mockTaiService)
    reset(mockLeppService)

    stubLinkUpdate(enabled = false)

    when(mockFeatureFlagService.get(eqTo(ShowTaxCalcTileToggle)))
      .thenReturn(Future.successful(FeatureFlag(ShowTaxCalcTileToggle, isEnabled = false)))

    when(mockTaiService.getTaxComponentsList(any(), any())(any(), any()))
      .thenReturn(Future.successful(List.empty))

    when(mockFandFService.isAnyFandFRelationships(any())(any()))
      .thenReturn(Future.successful(false))

    when(mockLeppService.getLeppLink(any(), any()))
      .thenReturn(Future.successful(None))

    when(mockConfigDecorator.taxCalcHomePageUrl).thenReturn("taxcalc/")
    when(mockConfigDecorator.taxCalcYearsToShow).thenReturn(4)
    when(mockConfigDecorator.ssoToActivateSaEnrolmentPinUrl).thenReturn("activate-sa-url")
    when(mockConfigDecorator.annualTaxSaSummariesTileLinkShow).thenReturn("ats/")
    when(mockConfigDecorator.manageTrustedHelpersUrl).thenReturn("trusted-helpers-url")
  }

  "getHomePageServices" must {
    val legacyMergeUrl    =
      controllers.interstitials.routes.InterstitialController.displayItsaMergePage.url
    val requestAccessUrl  =
      controllers.routes.SelfAssessmentController.redirectToEnrolForSa.url
    val viewAndChangeHome = "http://localhost:9081/manage-self-assessment"
    val chooseTaxYears    = s"$viewAndChangeHome/choose-tax-years-range"
    val chooseSaTaxYears  = s"$viewAndChangeHome/choose-tax-years-range-sa"

    case class SaTileScenario(
      name: String,
      saUserType: SelfAssessmentUserType,
      combinedLinkOff: Option[String],
      combinedLinkOn: Option[String],
      otherSaLinkOff: Option[String],
      otherSaLinkOn: Option[String]
    )

    val scenarios = Seq(
      SaTileScenario(
        "activated SA with MTD",
        ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")),
        Some(legacyMergeUrl),
        Some(chooseTaxYears),
        None,
        None
      ),
      SaTileScenario(
        "MTD with no SA enrolment",
        NotEnrolledSelfAssessmentUser(SaUtr("11")),
        None,
        Some(viewAndChangeHome),
        Some(requestAccessUrl),
        None
      ),
      SaTileScenario(
        "MTD with NonFiler SA status",
        NonFilerSelfAssessmentUser,
        None,
        Some(viewAndChangeHome),
        Some(controllers.interstitials.routes.InterstitialController.displaySaRegistrationPage.url),
        None
      ),
      SaTileScenario(
        "wrong SA credentials with MTD",
        WrongCredentialsSelfAssessmentUser(SaUtr("11")),
        Some(legacyMergeUrl),
        Some(chooseSaTaxYears),
        None,
        None
      ),
      SaTileScenario(
        "MTD with SA awaiting activation",
        NotYetActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")),
        None,
        None,
        Some("activate-sa-url"),
        Some("activate-sa-url")
      )
    )

    for {
      scenario <- scenarios
      enabled  <- Seq(false, true)
    }
      s"select the expected SA and MTD tiles for ${scenario.name} with the update enabled = $enabled" in {
        stubLinkUpdate(enabled)
        when(mockConfigDecorator.viewAndChangeHomeUrl).thenReturn(viewAndChangeHome)
        when(mockConfigDecorator.viewAndChangeChooseTaxYearsUrl).thenReturn(chooseTaxYears)
        when(mockConfigDecorator.viewAndChangeChooseSaTaxYearsUrl).thenReturn(chooseSaTaxYears)

        implicit val request: UserRequest[AnyContent] =
          buildRequest(scenario.saUserType, hasMtdItsaEnrolment = true)

        val result               = service.getHomePageServices().futureValue
        val expectedCombinedLink = if (enabled) scenario.combinedLinkOn else scenario.combinedLinkOff
        val expectedOtherSaLink  = if (enabled) scenario.otherSaLinkOn else scenario.otherSaLinkOff

        val combinedTiles = result.myServices.filter(_.id.contains("itsa"))
        val otherSaTiles  =
          result.otherServices.filter(tile => tile.id.contains("self-assessment") || tile.id.contains("itsa"))

        combinedTiles.map(_.link) mustBe expectedCombinedLink.toSeq.map(Some(_))
        combinedTiles.map(_.title) mustBe
          expectedCombinedLink.toSeq.map(_ => "Self Assessment and Making Tax Digital for Income Tax")
        combinedTiles.map(_.hintText) mustBe
          expectedCombinedLink.toSeq.map(_ => Some("View and manage your Income Tax obligations and payments."))
        otherSaTiles.map(_.link) mustBe expectedOtherSaLink.toSeq
      }

    Seq(false, true).foreach { enabled =>
      s"render the expected Welsh combined tile copy with the update enabled = $enabled" in {
        stubLinkUpdate(enabled)
        when(mockConfigDecorator.viewAndChangeChooseTaxYearsUrl).thenReturn(chooseTaxYears)

        val request                 =
          buildRequest(ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")), hasMtdItsaEnrolment = true)
        val welshMessages: Messages = MessagesImpl(Lang("cy"), messagesApi)
        val result                  =
          service.getHomePageServices()(request, implicitly[HeaderCarrier], welshMessages).futureValue

        val expectedHeading =
          if (enabled) "Hunanasesiad a’r cynllun Troi Treth yn Ddigidol ar gyfer Treth Incwm"
          else "Hunanasesiad a Throi Treth yn Ddigidol ar gyfer Treth Incwm"
        val expectedHint    =
          if (enabled) "Bwrw golwg dros a rheoli’ch rhwymedigaethau a'ch taliadau Treth Incwm."
          else "Bwrw golwg dros eich rhwymedigaethau a’ch taliadau Treth Incwm, a’u rheoli."

        val combinedTiles = result.myServices.filter(_.id.contains("itsa"))
        combinedTiles.map(_.title) mustBe Seq(expectedHeading)
        combinedTiles.map(_.hintText) mustBe Seq(Some(expectedHint))
      }
    }

    "return full homepage services for an activated SA user when not a trusted helper" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")))

      when(mockFeatureFlagService.get(eqTo(ShowTaxCalcTileToggle)))
        .thenReturn(Future.successful(FeatureFlag(ShowTaxCalcTileToggle, isEnabled = true)))

      val result = service.getHomePageServices().futureValue

      result.myServices mustBe Seq(
        MyService(
          "Pay As You Earn (PAYE)",
          Some(controllers.routes.RedirectToPayeController.redirectToPaye.url),
          None,
          Map(),
          Some("Income"),
          Some("Pay As You Earn (PAYE)"),
          id = Some("paye")
        ),
        MyService(
          s"Your tax calculation — PAYE ${TaxYear.current.back(4).startYear} to ${TaxYear.current.startYear}",
          Some("taxcalc/"),
          None,
          Map(),
          Some("Income"),
          Some("Tax Calculation"),
          id = Some("tax-calc")
        ),
        MyService(
          "Self Assessment",
          Some(controllers.interstitials.routes.InterstitialController.displaySelfAssessment.url),
          Some(
            s"View and manage your Self Assessment tax return. The deadline for online returns is 31 January ${TaxYear.current.startYear + 1}."
          ),
          Map(),
          Some("Income"),
          Some("Self Assessment"),
          id = Some("self-assessment")
        ),
        MyService(
          "National Insurance and State Pension",
          Some(controllers.interstitials.routes.InterstitialController.displayNISP.url),
          None,
          Map(),
          Some("Income"),
          Some("National Insurance and State Pension"),
          id = Some("state-pension")
        )
      )

      result.otherServices mustBe Seq(
        OtherService(
          "Making Tax Digital for Income Tax",
          controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url,
          Map(),
          Some("MTDIT"),
          Some("Making Tax Digital for Income Tax"),
          id = Some("mtdit"),
          Some(
            "If you're a sole trader or landlord, there's a new way to report your income and expenses. Find out more."
          )
        ),
        OtherService(
          "Child Benefit",
          controllers.interstitials.routes.InterstitialController.displayChildBenefitsSingleAccountView.url,
          Map(),
          Some("Benefits"),
          Some("Child Benefit"),
          id = Some("child-benefit")
        ),
        OtherService(
          "Annual Tax Summary",
          "ats/",
          Map(),
          Some("Tax Summaries"),
          Some("Annual Tax Summary"),
          id = Some("tax-summary")
        ),
        OtherService(
          "Marriage Allowance",
          "/marriage-allowance-application/history",
          Map(),
          Some("Benefits"),
          Some("Marriage Allowance"),
          id = Some("marriage-allowance")
        ),
        OtherService(
          "Trusted helpers",
          "trusted-helpers-url",
          Map(),
          Some("Account"),
          Some("Trusted helpers"),
          id = Some("trusted-helper")
        )
      )
    }

    "return LEPP in myServices with current-service content when the backend returns a link" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockLeppService.getLeppLink(any(), any()))
        .thenReturn(Future.successful(Some(LeppLink.CurrentServiceLink("lepp-start-url"))))

      val result = service.getHomePageServices().futureValue

      result.myServices              must contain(
        MyService(
          "Low earner's pension payment",
          Some("lepp-start-url"),
          Some("View and accept your low earner's pension payment."),
          Map(),
          Some("Benefits"),
          Some("Low earner's pension payment (LEPP)"),
          id = Some("lepp")
        )
      )
      result.otherServices.map(_.id) must not contain Some("lepp")
    }

    "return LEPP in otherServices with eligibility content when the user is below CL250" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockLeppService.getLeppLink(any(), any()))
        .thenReturn(Future.successful(Some(LeppLink.OtherServiceLink("lepp-start-url"))))

      val result = service.getHomePageServices().futureValue

      result.otherServices        must contain(
        OtherService(
          "Low earner's pension payment",
          "lepp-start-url",
          Map(),
          Some("Benefits"),
          Some("Low earner's pension payment (LEPP)"),
          id = Some("lepp"),
          Some("Check if you are eligible for a low earner's pension payment")
        )
      )
      result.myServices.map(_.id) must not contain Some("lepp")
    }

    "return self assessment in myServices for activated online filer" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")))

      val result = service.getHomePageServices().futureValue

      result.myServices.flatMap(_.link)     must contain(
        controllers.interstitials.routes.InterstitialController.displaySelfAssessment.url
      )
      result.otherServices.flatMap(_.title) must not contain "Self Assessment"
      result.otherServices.map(_.link)      must not contain
        controllers.routes.SelfAssessmentController.requestAccess.url
    }

    "return self assessment and MTD in myServices for wrong credentials user" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(WrongCredentialsSelfAssessmentUser(SaUtr("11")))

      val result = service.getHomePageServices().futureValue

      result.otherServices.flatMap(_.title) must not contain "Self Assessment"
      result.myServices                     must contain(
        MyService(
          "Self Assessment",
          Some(controllers.routes.SaWrongCredentialsController.landingPage().url),
          Some(messages("title.signed_in_wrong_account.stop")),
          Map(),
          Some("Income"),
          Some("Self Assessment"),
          id = Some("self-assessment")
        )
      )
      result.otherServices                  must contain(
        OtherService(
          messages("label.mtd_for_it"),
          controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url,
          gaAction = Some("MTDIT"),
          gaLabel = Some("Making Tax Digital for Income Tax"),
          id = Some("mtdit"),
          Some(
            "If you're a sole trader or landlord, there's a new way to report your income and expenses. Find out more."
          )
        )
      )
    }

    "return combined MTD/SA tile in myServices for activated online filer with HMRC-MTD-IT when redesign is true" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")), hasMtdItsaEnrolment = true)

      val result = service.getHomePageServices().futureValue

      result.myServices                 must contain(
        MyService(
          messages("label.mtd_for_itsa"),
          Some(controllers.interstitials.routes.InterstitialController.displayItsaMergePage.url),
          Some(messages("label.view_and_manage_your_income_tax_obligations_and_payments")),
          Map(),
          Some("Income"),
          Some("MTD IT & SA"),
          id = Some("itsa")
        )
      )
      result.myServices.map(_.title)    must contain(messages("label.mtd_for_itsa"))
      result.otherServices.map(_.title) must not contain messages("label.mtd_for_itsa")
      result.otherServices.map(_.title) must not contain messages("label.self_assessment")
      result.otherServices.map(_.link)  must not contain
        controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url
    }

    "return combined MTD/SA tile in myServices for activated online filer with HMRC-MTD-IT when redesign is false" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")), hasMtdItsaEnrolment = true)

      val result = service.getHomePageServices().futureValue

      result.myServices                 must contain(
        MyService(
          messages("label.mtd_for_itsa"),
          Some(controllers.interstitials.routes.InterstitialController.displayItsaMergePage.url),
          Some(messages("label.view_and_manage_your_income_tax_obligations_and_payments")),
          Map(),
          Some("Income"),
          Some("MTD IT & SA"),
          id = Some("itsa")
        )
      )
      result.myServices.map(_.title)    must contain(messages("label.mtd_for_itsa"))
      result.otherServices.map(_.title) must not contain messages("label.mtd_for_itsa")
      result.otherServices.map(_.title) must not contain messages("label.self_assessment")
      result.otherServices.map(_.link)  must not contain
        controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url
    }

    "return combined MTD/SA tile in myServices for wrong credentials user with HMRC-MTD-IT when redesign is true" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(WrongCredentialsSelfAssessmentUser(SaUtr("11")), hasMtdItsaEnrolment = true)

      val result = service.getHomePageServices().futureValue

      result.myServices                 must contain(
        MyService(
          messages("label.mtd_for_itsa"),
          Some(controllers.interstitials.routes.InterstitialController.displayItsaMergePage.url),
          Some(messages("label.view_and_manage_your_income_tax_obligations_and_payments")),
          Map(),
          Some("Income"),
          Some("MTD IT & SA"),
          id = Some("itsa")
        )
      )
      result.myServices.map(_.title)    must contain(messages("label.mtd_for_itsa"))
      result.otherServices.map(_.title) must not contain messages("label.mtd_for_itsa")
      result.otherServices.map(_.title) must not contain messages("label.self_assessment")
      result.otherServices.map(_.link)  must not contain
        controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url
    }

    "return combined MTD/SA tile in myServices for wrong credentials user with HMRC-MTD-IT when redesign is false" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(WrongCredentialsSelfAssessmentUser(SaUtr("11")), hasMtdItsaEnrolment = true)

      val result = service.getHomePageServices().futureValue

      result.myServices                 must contain(
        MyService(
          messages("label.mtd_for_itsa"),
          Some(controllers.interstitials.routes.InterstitialController.displayItsaMergePage.url),
          Some(messages("label.view_and_manage_your_income_tax_obligations_and_payments")),
          Map(),
          Some("Income"),
          Some("MTD IT & SA"),
          id = Some("itsa")
        )
      )
      result.myServices.map(_.title)    must contain(messages("label.mtd_for_itsa"))
      result.otherServices.map(_.title) must not contain messages("label.mtd_for_itsa")
      result.otherServices.map(_.title) must not contain messages("label.self_assessment")
      result.otherServices.map(_.link)  must not contain
        controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url
    }

    "return Welsh content for combined MTD/SA tile in myServices for activated online filer with HMRC-MTD-IT" in {
      implicit val welshMessages: Messages          = MessagesImpl(Lang("cy"), messagesApi)
      implicit val request: UserRequest[AnyContent] =
        buildRequest(ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")), hasMtdItsaEnrolment = true)

      val result = service.getHomePageServices().futureValue

      val itsaService = result.myServices.find(_.id.contains("itsa"))
      itsaService.map(_.title) mustBe Some(welshMessages("label.mtd_for_itsa"))
      itsaService.flatMap(_.hintText) mustBe Some(
        welshMessages("label.view_and_manage_your_income_tax_obligations_and_payments")
      )
      result.myServices.map(_.title)    must contain(welshMessages("label.mtd_for_itsa"))
      result.otherServices.map(_.title) must not contain welshMessages("label.mtd_for_itsa")
      result.otherServices.map(_.title) must not contain welshMessages("label.self_assessment")
    }

    "return self assessment and MTD in otherServices for not yet activated SA user" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(NotYetActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")))

      val result = service.getHomePageServices().futureValue

      result.otherServices must contain(
        OtherService(
          "Self Assessment",
          "activate-sa-url",
          Map(),
          Some("Income"),
          Some("Self Assessment"),
          id = Some("self-assessment"),
          Some("Activate your Self Assessment.")
        )
      )
      result.otherServices must contain(
        OtherService(
          messages("label.mtd_for_it"),
          controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url,
          gaAction = Some("MTDIT"),
          gaLabel = Some("Making Tax Digital for Income Tax"),
          id = Some("mtdit"),
          Some(
            "If you're a sole trader or landlord, there's a new way to report your income and expenses. Find out more."
          )
        )
      )

      result.myServices.map(_.title) must not contain "Self Assessment"
    }

    "return self assessment and MTD in otherServices for not enrolled SA user" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(NotEnrolledSelfAssessmentUser(SaUtr("11")))

      val result = service.getHomePageServices().futureValue

      result.otherServices           must contain(
        OtherService(
          "Self Assessment",
          controllers.routes.SelfAssessmentController.redirectToEnrolForSa.url,
          Map(),
          Some("Income"),
          Some("Self Assessment"),
          id = Some("self-assessment"),
          Some("Request access to your Self Assessment.")
        )
      )
      result.otherServices           must contain(
        OtherService(
          messages("label.mtd_for_it"),
          controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url,
          gaAction = Some("MTDIT"),
          gaLabel = Some("Making Tax Digital for Income Tax"),
          id = Some("mtdit"),
          Some(
            "If you're a sole trader or landlord, there's a new way to report your income and expenses. Find out more."
          )
        )
      )
      result.myServices.map(_.title) must not contain "Self Assessment"
    }

    "not return any self assessment or MTD service in myServices for non filer user" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(NonFilerSelfAssessmentUser)

      val result = service.getHomePageServices().futureValue

      result.myServices.map(_.title)   must not contain "Self Assessment"
      result.myServices.map(_.title)   must not contain "Making Tax Digital for Income Tax"
      result.otherServices.map(_.link) must not contain
        controllers.routes.SelfAssessmentController.requestAccess.url
      result.otherServices.map(_.link) must not contain
        controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url
    }

    "return self assessment in otherServices for non filer user" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(NonFilerSelfAssessmentUser)

      val result = service.getHomePageServices(isRedesign = true).futureValue

      result.otherServices.map(_.title)    must contain("Self Assessment")
      result.otherServices.map(_.link)     must contain("/personal-account/self-assessment-who-needs-to-register")
      result.otherServices.map(_.hintText) must contain(
        Some("Check how to register for Self Assessment if you need to send a tax return.")
      )
    }

    "return welsh content version of self assessment in otherServices for non filer user" in {
      implicit val welshMessages: Messages          = MessagesImpl(Lang("cy"), messagesApi)
      implicit val request: UserRequest[AnyContent] =
        buildRequest(NonFilerSelfAssessmentUser)

      val result = service.getHomePageServices(isRedesign = true).futureValue

      result.otherServices.map(_.title)    must contain("Hunanasesiad")
      result.otherServices.map(_.link)     must contain("/personal-account/self-assessment-who-needs-to-register")
      result.otherServices.map(_.hintText) must contain(
        Some("Gwiriwch sut i gofrestru ar gyfer Hunanasesiad os oes angen i chi anfon Ffurflen Dreth.")
      )
    }

    "return no tax calculation service when trusted helper is active" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(
          ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")),
          trustedHelper =
            Some(TrustedHelper("principal", "attorney", "return-url", Some(generatedTrustedHelperNino.nino)))
        )

      val result = service.getHomePageServices().futureValue

      result.myServices.map(_.gaLabel) must not contain Some("Tax Calculation")
      verify(mockFeatureFlagService, times(0)).get(eqTo(ShowTaxCalcTileToggle))
    }

    "return no self assessment, child benefit, annual tax summary, marriage allowance or trusted helpers when trusted helper is active" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest(
          ActivatedOnlineFilerSelfAssessmentUser(SaUtr("11")),
          trustedHelper =
            Some(TrustedHelper("principal", "attorney", "return-url", Some(generatedTrustedHelperNino.nino)))
        )

      val result = service.getHomePageServices().futureValue

      result.myServices mustBe Seq(
        MyService(
          "Pay As You Earn (PAYE)",
          Some(controllers.routes.RedirectToPayeController.redirectToPaye.url),
          None,
          Map(),
          Some("Income"),
          Some("Pay As You Earn (PAYE)"),
          id = Some("paye")
        ),
        MyService(
          "National Insurance and State Pension",
          Some(controllers.interstitials.routes.InterstitialController.displayNISP.url),
          None,
          Map(),
          Some("Income"),
          Some("National Insurance and State Pension"),
          id = Some("state-pension")
        )
      )

      result.otherServices mustBe Seq.empty

      verify(mockTaiService, times(0)).getTaxComponentsList(any(), any())(any(), any())
      verify(mockFandFService, times(0)).isAnyFandFRelationships(any())(any())
    }

    "return no tax calculation service when feature flag is disabled" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockFeatureFlagService.get(eqTo(ShowTaxCalcTileToggle)))
        .thenReturn(Future.successful(FeatureFlag(ShowTaxCalcTileToggle, isEnabled = false)))

      val result = service.getHomePageServices().futureValue

      result.myServices.map(_.gaLabel) must not contain Some("Tax Calculation")
    }

    "return tax calculation service when feature flag is enabled" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockFeatureFlagService.get(eqTo(ShowTaxCalcTileToggle)))
        .thenReturn(Future.successful(FeatureFlag(ShowTaxCalcTileToggle, isEnabled = true)))

      val result = service.getHomePageServices().futureValue

      result.myServices must contain(
        MyService(
          s"Your tax calculation — PAYE ${TaxYear.current.back(4).startYear} to ${TaxYear.current.startYear}",
          Some("taxcalc/"),
          None,
          Map(),
          Some("Income"),
          Some("Tax Calculation"),
          id = Some("tax-calc")
        )
      )
    }

    "return marriage allowance in myServices when MarriageAllowanceTransferred tax component exists" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockTaiService.getTaxComponentsList(any(), any())(any(), any()))
        .thenReturn(Future.successful(List("MarriageAllowanceTransferred")))

      val result = service.getHomePageServices().futureValue

      result.myServices must contain(
        MyService(
          "Marriage Allowance",
          Some("/marriage-allowance-application/history"),
          Some("You currently transfer part of your Personal Allowance to your partner."),
          Map(),
          Some("Benefits"),
          Some("Marriage Allowance"),
          id = Some("marriage-allowance")
        )
      )

      result.otherServices.map(_.title) must not contain "Marriage Allowance"
    }

    "return marriage allowance in myServices when MarriageAllowanceReceived tax component exists" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockTaiService.getTaxComponentsList(any(), any())(any(), any()))
        .thenReturn(Future.successful(List("MarriageAllowanceReceived")))

      val result = service.getHomePageServices().futureValue

      result.myServices must contain(
        MyService(
          "Marriage Allowance",
          Some("/marriage-allowance-application/history"),
          Some("Your partner currently transfers part of their Personal Allowance to you."),
          Map(),
          Some("Benefits"),
          Some("Marriage Allowance"),
          id = Some("marriage-allowance")
        )
      )

      result.otherServices.map(_.title) must not contain "Marriage Allowance"
    }

    "return marriage allowance in otherServices when there are no marriage allowance tax components" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockTaiService.getTaxComponentsList(any(), any())(any(), any()))
        .thenReturn(Future.successful(List.empty))

      val result = service.getHomePageServices().futureValue

      result.otherServices must contain(
        OtherService(
          "Marriage Allowance",
          "/marriage-allowance-application/history",
          Map(),
          Some("Benefits"),
          Some("Marriage Allowance"),
          id = Some("marriage-allowance")
        )
      )
    }

    "return trusted helpers in myServices when fandf relationships exist" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockFandFService.isAnyFandFRelationships(any())(any()))
        .thenReturn(Future.successful(true))

      val result = service.getHomePageServices().futureValue

      result.myServices must contain(
        MyService(
          "Trusted helpers",
          Some("trusted-helpers-url"),
          None,
          Map(),
          Some("Account"),
          Some("Trusted helpers"),
          id = Some("trusted-helper")
        )
      )

      result.otherServices.map(_.title) must not contain "Trusted helpers"
    }

    "return trusted helpers in otherServices when fandf relationships do not exist" in {
      implicit val request: UserRequest[AnyContent] =
        buildRequest()

      when(mockFandFService.isAnyFandFRelationships(any())(any()))
        .thenReturn(Future.successful(false))

      val result = service.getHomePageServices().futureValue

      result.otherServices must contain(
        OtherService(
          "Trusted helpers",
          "trusted-helpers-url",
          Map(),
          Some("Account"),
          Some("Trusted helpers"),
          id = Some("trusted-helper")
        )
      )

      result.myServices.map(_.title) must not contain "Trusted helpers"
    }

    "set approved existing hintText on services when isRedesign is true" in {
      implicit val request: UserRequest[AnyContent] = buildRequest()

      when(mockFeatureFlagService.get(eqTo(ShowTaxCalcTileToggle)))
        .thenReturn(Future.successful(FeatureFlag(ShowTaxCalcTileToggle, isEnabled = true)))

      val result = service.getHomePageServices(isRedesign = true).futureValue

      result.myServices.find(_.title == "Pay As You Earn (PAYE)").flatMap(_.hintText) mustBe
        Some(messages("label.your_income_from_employers_and_private_pensions_"))
      result.myServices.find(_.gaLabel.contains("Tax Calculation")).flatMap(_.hintText) mustBe
        Some(messages("label.check_whether_you_paid_too_much_or_too_little_tax_in_a_previous_tax_year"))
      result.myServices.find(_.title == "National Insurance and State Pension").flatMap(_.hintText) mustBe
        Some(s"${messages("label.view_national_insurance")} ${messages("label.view_state_pension")}")
      result.otherServices.find(_.title == "Child Benefit").flatMap(_.hintText) mustBe
        Some(messages("label.get_help_with_the_cost_of_bringing_up_children"))
      result.otherServices.find(_.title == "Annual Tax Summary").flatMap(_.hintText) mustBe
        Some(messages("card.ats.text"))
      result.otherServices.find(_.title == "Marriage Allowance").flatMap(_.hintText) mustBe
        Some(messages("label.transfer_part_of_your_personal_allowance_to_your_partner_"))
      result.otherServices.find(_.title == "Trusted helpers").flatMap(_.hintText) mustBe
        Some(messages("label.trusted_helpers_content"))
    }

    "not set hintText on services when isRedesign is false except Self Assessment" in {
      implicit val request: UserRequest[AnyContent] = buildRequest()

      when(mockFeatureFlagService.get(eqTo(ShowTaxCalcTileToggle)))
        .thenReturn(Future.successful(FeatureFlag(ShowTaxCalcTileToggle, isEnabled = true)))

      val result = service.getHomePageServices().futureValue

      val (selfAssessmentService, remainingOtherServices) = result.otherServices.partition(_.title == "Self Assessment")

      result.myServices.foreach(_.hintText mustBe None)
      remainingOtherServices.foreach(_.hintText mustBe None)
      selfAssessmentService.map(_.hintText) mustBe Seq(
        Some("Check how to register for Self Assessment if you need to send a tax return.")
      )
    }
  }
}
