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

import com.google.inject.Inject
import config.ConfigDecorator
import controllers.auth.requests.UserRequest
import models.*
import models.admin.ShowTaxCalcTileToggle
import models.admin.ViewAndChangeLinkUpdateToggle
import play.api.i18n.Messages
import uk.gov.hmrc.auth.core.Enrolment
import uk.gov.hmrc.http.HeaderCarrier
import uk.gov.hmrc.mongoFeatureToggles.services.FeatureFlagService
import uk.gov.hmrc.time.CurrentTaxYear

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}

class HomePageServicesProvider @Inject() (
  configDecorator: ConfigDecorator,
  featureFlagService: FeatureFlagService,
  fandFService: FandFService,
  taiService: TaiService,
  leppService: LeppService
)(implicit ec: ExecutionContext)
    extends CurrentTaxYear {

  private val MtdItsaEnrolmentKey = "HMRC-MTD-IT"

  def getHomePageServices(isRedesign: Boolean = false)(implicit
    request: UserRequest[?],
    hc: HeaderCarrier,
    messages: Messages
  ): Future[HomePageServices] = {

    val isTrustedHelperUser = request.trustedHelper.isDefined
    val nino                = request.authNino

    def marriageAllowanceF(isRedesign: Boolean): Future[Seq[HomePageService]] =
      if (isTrustedHelperUser) Future.successful(Seq.empty)
      else taiService.getTaxComponentsList(nino, current.currentYear).map(buildMarriageAllowanceServices(_, isRedesign))

    def trustedHelperF(isRedesign: Boolean): Future[Seq[HomePageService]] =
      if (isTrustedHelperUser) Future.successful(Seq.empty)
      else fandFService.isAnyFandFRelationships(nino).map(buildTrustedHelperServices(_, isRedesign))

    val hasMtdItsa = userHasMtdItsaEnrolment(request.enrolments)

    for {
      updateLinks         <-
        if (hasMtdItsa && !isTrustedHelperUser) {
          featureFlagService.get(ViewAndChangeLinkUpdateToggle).map(_.isEnabled)
        } else {
          Future.successful(false)
        }
      selfAssessmentMy    <- getMySelfAssessment(request.saUserType, hasMtdItsa, isTrustedHelperUser, updateLinks)
      payAsYouEarn        <- getPayAsYouEarn(isRedesign)
      taxCalc             <- getTaxCalculation(isTrustedHelperUser, isRedesign)
      nationalInsurance   <- getNationalInsurance(isRedesign)
      selfAssessmentOther <- getOtherSelfAssessment(request.saUserType, hasMtdItsa, isTrustedHelperUser, updateLinks)
      mtdOther            <- getMtdOtherService(isTrustedHelperUser)
      childBenefit        <- getChildBenefit(isTrustedHelperUser, isRedesign)
      lepp                <- getLepp(isTrustedHelperUser)
      annualTaxSummary    <- getAnnualTaxSummaries(isTrustedHelperUser, isRedesign)
      marriageAllowance   <- marriageAllowanceF(isRedesign)
      trustedHelper       <- trustedHelperF(isRedesign)
    } yield HomePageServices(
      Seq(
        payAsYouEarn,
        taxCalc,
        selfAssessmentMy,
        nationalInsurance,
        selfAssessmentOther,
        mtdOther,
        childBenefit,
        lepp,
        annualTaxSummary
      ).flatten ++ marriageAllowance ++ trustedHelper
    )
  }

  private def userHasMtdItsaEnrolment(enrolments: Set[Enrolment]): Boolean =
    enrolments.exists(_.key == MtdItsaEnrolmentKey)

  private def combinedMtdSaTile(href: String, updateLinks: Boolean)(implicit
    messages: Messages
  ): MyService = {
    val (headingKey, hintKey) =
      if (updateLinks) {
        (
          "label.mtd_for_itsa_view_and_change",
          "label.view_and_manage_your_income_tax_obligations_and_payments_view_and_change"
        )
      } else {
        (
          "label.mtd_for_itsa",
          "label.view_and_manage_your_income_tax_obligations_and_payments"
        )
      }

    MyService(
      messages(headingKey),
      Some(href),
      Some(messages(hintKey)),
      gaAction = Some("Income"),
      gaLabel = Some("MTD IT & SA"),
      id = Some("itsa")
    )
  }

  private def mySaTile(href: String, body: String)(implicit messages: Messages): MyService =
    MyService(
      messages("label.self_assessment"),
      Some(href),
      Option(body).filter(_.nonEmpty),
      gaAction = Some("Income"),
      gaLabel = Some("Self Assessment"),
      id = Some("self-assessment")
    )

  private def otherSaTile(title: String, linkUrl: String, hint: Option[String]): OtherService =
    OtherService(
      title,
      linkUrl,
      gaAction = Some("Income"),
      gaLabel = Some("Self Assessment"),
      id = Some("self-assessment"),
      hintText = hint
    )

  private def mtdTile(linkUrl: String)(implicit messages: Messages): OtherService =
    OtherService(
      messages("label.mtd_for_it"),
      linkUrl,
      gaAction = Some("MTDIT"),
      gaLabel = Some("Making Tax Digital for Income Tax"),
      id = Some("mtdit"),
      hintText = Some(messages("label.mtdit.p1"))
    )

  private def getMySelfAssessment(
    saUserType: SelfAssessmentUserType,
    hasMtdItsa: Boolean,
    isTrustedHelperUser: Boolean,
    updateLinks: Boolean
  )(implicit messages: Messages): Future[Option[MyService]] =
    Future.successful {
      if (isTrustedHelperUser) {
        None
      } else {
        (saUserType, hasMtdItsa, updateLinks) match {
          case (ActivatedOnlineFilerSelfAssessmentUser(_), true, true) =>
            Some(combinedMtdSaTile(configDecorator.viewAndChangeChooseTaxYearsUrl, updateLinks = true))

          case (WrongCredentialsSelfAssessmentUser(_), true, true) =>
            Some(combinedMtdSaTile(configDecorator.viewAndChangeChooseSaTaxYearsUrl, updateLinks = true))

          case (NotEnrolledSelfAssessmentUser(_), true, true) | (NonFilerSelfAssessmentUser, true, true) =>
            Some(combinedMtdSaTile(configDecorator.viewAndChangeHomeUrl, updateLinks = true))

          case (ActivatedOnlineFilerSelfAssessmentUser(_), true, false) |
              (WrongCredentialsSelfAssessmentUser(_), true, false) =>
            Some(
              combinedMtdSaTile(
                controllers.interstitials.routes.InterstitialController.displayItsaMergePage.url,
                updateLinks = false
              )
            )

          case (ActivatedOnlineFilerSelfAssessmentUser(_), false, _) =>
            Some(
              mySaTile(
                href = controllers.interstitials.routes.InterstitialController.displaySelfAssessment.url,
                body = messages("label.viewAndManageSA", (current.currentYear + 1).toString)
              )
            )

          case (WrongCredentialsSelfAssessmentUser(_), false, _) =>
            Some(
              mySaTile(
                href = controllers.routes.SaWrongCredentialsController.landingPage().url,
                body = messages("title.signed_in_wrong_account.stop")
              )
            )

          case _ =>
            None
        }
      }
    }

  private def getOtherSelfAssessment(
    saUserType: SelfAssessmentUserType,
    hasMtdItsa: Boolean,
    isTrustedHelperUser: Boolean,
    updateLinks: Boolean
  )(implicit messages: Messages): Future[Option[OtherService]] =
    Future.successful {
      if (isTrustedHelperUser) {
        None
      } else {
        (saUserType, hasMtdItsa, updateLinks) match {
          case (NotEnrolledSelfAssessmentUser(_), true, true) | (NonFilerSelfAssessmentUser, true, true) =>
            None

          case (NotEnrolledSelfAssessmentUser(_), _, _) =>
            Some(
              otherSaTile(
                title = messages("label.self_assessment"),
                linkUrl = controllers.routes.SelfAssessmentController.redirectToEnrolForSa.url,
                hint = Some(messages("label.request_access_to_your_sa"))
              )
            )

          case (NotYetActivatedOnlineFilerSelfAssessmentUser(_), _, _) =>
            Some(
              otherSaTile(
                title = messages("label.self_assessment"),
                linkUrl = configDecorator.ssoToActivateSaEnrolmentPinUrl,
                hint = Some(messages("label.activate_your_self_assessment"))
              )
            )

          case (NonFilerSelfAssessmentUser, _, _) =>
            Some(
              otherSaTile(
                title = messages("label.self_assessment"),
                linkUrl = controllers.interstitials.routes.InterstitialController.displaySaRegistrationPage.url,
                hint = Some(messages("label.other_services.sa.reg.card.hint"))
              )
            )

          case _ =>
            None
        }
      }
    }

  private def getMtdOtherService(
    isTrustedHelperUser: Boolean
  )(implicit request: UserRequest[?], messages: Messages): Future[Option[OtherService]] =
    if (isTrustedHelperUser) {
      Future.successful(None)
    } else {
      val hasActiveMtd = userHasMtdItsaEnrolment(request.enrolments)

      (hasActiveMtd, request.isSa) match {
        case (false, true) =>
          Future.successful(
            Some(
              mtdTile(
                controllers.interstitials.routes.MtdAdvertInterstitialController.displayMTDITPage.url
              )
            )
          )
        case _             => Future.successful(None)
      }
    }

  private def getPayAsYouEarn(isRedesign: Boolean)(implicit messages: Messages): Future[Option[MyService]] =
    Future.successful(
      Some(
        MyService(
          messages("label.pay_as_you_earn_paye"),
          Some(controllers.routes.RedirectToPayeController.redirectToPaye.url),
          Option.when(isRedesign)(messages("label.your_income_from_employers_and_private_pensions_")),
          gaAction = Some("Income"),
          gaLabel = Some("Pay As You Earn (PAYE)"),
          id = Some("paye")
        )
      )
    )

  private def getTaxCalculation(isTrustedHelperUser: Boolean, isRedesign: Boolean)(implicit
    messages: Messages
  ): Future[Option[MyService]] =
    if (isTrustedHelperUser) {
      Future.successful(None)
    } else {
      featureFlagService.get(ShowTaxCalcTileToggle).map { taxCalcTileFlag =>
        if (taxCalcTileFlag.isEnabled) {
          Some(
            MyService(
              messages(
                "label.tax_calc_option",
                s"${current.back(configDecorator.taxCalcYearsToShow).startYear}",
                s"${current.startYear}"
              ),
              Some(configDecorator.taxCalcHomePageUrl),
              Option.when(isRedesign)(
                messages("label.check_whether_you_paid_too_much_or_too_little_tax_in_a_previous_tax_year")
              ),
              gaAction = Some("Income"),
              gaLabel = Some("Tax Calculation"),
              id = Some("tax-calc")
            )
          )
        } else {
          None
        }
      }
    }

  private def getNationalInsurance(isRedesign: Boolean)(implicit messages: Messages): Future[Option[MyService]] =
    Future.successful(
      Some(
        MyService(
          messages("label.new_national_insurance_and_state_pension"),
          Some(controllers.interstitials.routes.InterstitialController.displayNISP.url),
          Option.when(isRedesign)(
            s"${messages("label.view_national_insurance")} ${messages("label.view_state_pension")}"
          ),
          gaAction = Some("Income"),
          gaLabel = Some("National Insurance and State Pension"),
          id = Some("state-pension")
        )
      )
    )

  private def getChildBenefit(isTrustedHelperUser: Boolean, isRedesign: Boolean)(implicit
    messages: Messages
  ): Future[Option[OtherService]] =
    Future.successful {
      if (isTrustedHelperUser) {
        None
      } else {
        Some(
          OtherService(
            messages("label.child_benefit"),
            controllers.interstitials.routes.InterstitialController.displayChildBenefitsSingleAccountView.url,
            gaAction = Some("Benefits"),
            gaLabel = Some("Child Benefit"),
            id = Some("child-benefit"),
            hintText = Option.when(isRedesign)(messages("label.get_help_with_the_cost_of_bringing_up_children"))
          )
        )
      }
    }

  private def currentLeppTile(linkUrl: String)(implicit messages: Messages): MyService =
    MyService(
      messages("label.lepp.title"),
      Some(linkUrl),
      gaAction = Some("Benefits"),
      gaLabel = Some("Low earner's pension payment (LEPP)"),
      id = Some("lepp"),
      hintText = Some(messages("label.lepp.hint"))
    )

  private def otherLeppTile(linkUrl: String)(implicit messages: Messages): OtherService =
    OtherService(
      messages("label.lepp.other.title"),
      linkUrl,
      gaAction = Some("Benefits"),
      gaLabel = Some("Low earner's pension payment (LEPP)"),
      id = Some("lepp"),
      hintText = Some(messages("label.lepp.other.hint"))
    )

  private def getLepp(
    isTrustedHelperUser: Boolean
  )(implicit hc: HeaderCarrier, request: UserRequest[?], messages: Messages): Future[Option[HomePageService]] =
    if (isTrustedHelperUser) {
      Future.successful(None)
    } else {
      leppService.getLeppLink.map(
        _.map {
          case LeppLink.CurrentServiceLink(url) => currentLeppTile(url)
          case LeppLink.OtherServiceLink(url)   => otherLeppTile(url)
        }
      )
    }

  private def getAnnualTaxSummaries(isTrustedHelperUser: Boolean, isRedesign: Boolean)(implicit
    messages: Messages
  ): Future[Option[OtherService]] =
    Future.successful {
      if (isTrustedHelperUser) {
        None
      } else {
        Some(
          OtherService(
            messages("card.ats.heading"),
            configDecorator.annualTaxSaSummariesTileLinkShow,
            gaAction = Some("Tax Summaries"),
            gaLabel = Some("Annual Tax Summary"),
            id = Some("tax-summary"),
            hintText = Option.when(isRedesign)(messages("card.ats.text"))
          )
        )
      }
    }

  private def buildMarriageAllowanceServices(taxComponents: List[String], isRedesign: Boolean)(implicit
    messages: Messages
  ): Seq[HomePageService] =
    taxComponents match {
      case components if components.contains("MarriageAllowanceReceived") =>
        Seq(
          MyService(
            messages("title.marriage_allowance"),
            Some("/marriage-allowance-application/history"),
            Some(messages("label.your_partner_currently_transfers_part_of_their_personal_allowance_to_you")),
            gaAction = Some("Benefits"),
            gaLabel = Some("Marriage Allowance"),
            id = Some("marriage-allowance")
          )
        )

      case components if components.contains("MarriageAllowanceTransferred") =>
        Seq(
          MyService(
            messages("title.marriage_allowance"),
            Some("/marriage-allowance-application/history"),
            Some(messages("label.you_currently_transfer_part_of_your_personal_allowance_to_your_partner")),
            gaAction = Some("Benefits"),
            gaLabel = Some("Marriage Allowance"),
            id = Some("marriage-allowance")
          )
        )

      case _ =>
        Seq(
          OtherService(
            messages("title.marriage_allowance"),
            "/marriage-allowance-application/history",
            gaAction = Some("Benefits"),
            gaLabel = Some("Marriage Allowance"),
            id = Some("marriage-allowance"),
            hintText =
              Option.when(isRedesign)(messages("label.transfer_part_of_your_personal_allowance_to_your_partner_"))
          )
        )
    }

  private def buildTrustedHelperServices(hasRelationships: Boolean, isRedesign: Boolean)(implicit
    messages: Messages
  ): Seq[HomePageService] =
    if (hasRelationships) {
      Seq(
        MyService(
          messages("label.trusted_helpers_heading"),
          Some(configDecorator.manageTrustedHelpersUrl),
          Option.when(isRedesign)(messages("label.trusted_helpers_content")),
          gaAction = Some("Account"),
          gaLabel = Some("Trusted helpers"),
          id = Some("trusted-helper")
        )
      )
    } else {
      Seq(
        OtherService(
          messages("label.trusted_helpers_heading"),
          configDecorator.manageTrustedHelpersUrl,
          gaAction = Some("Account"),
          gaLabel = Some("Trusted helpers"),
          id = Some("trusted-helper"),
          hintText = Option.when(isRedesign)(messages("label.trusted_helpers_content"))
        )
      )
    }

  override def now: () => LocalDate = LocalDate.now
}
