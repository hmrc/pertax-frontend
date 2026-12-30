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

package views.html

import config.ConfigDecorator
import controllers.auth.requests.UserRequest
import controllers.bindable.Origin
import models.admin.PtapActivityTabToggle
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{reset, when}
import play.api
import play.api.Application
import play.api.mvc.AnyContentAsEmpty
import play.api.test.FakeRequest
import play.twirl.api.Html
import repositories.JourneyCacheRepository
import services.{TabContentService, TasksService}
import testUtils.HmrcCardModelFixtures
import testUtils.UserRequestFixture.buildUserRequest
import uk.gov.hmrc.domain.SaUtrGenerator
import uk.gov.hmrc.mongoFeatureToggles.model.FeatureFlag
import viewmodels.{CardContainerModel, PtapAlertBanner, PtapHomeViewModel, SecondaryNavModel, TabModel}
import viewmodels.TabEnum.*

import scala.concurrent.Future

class PtapHomeViewSpec extends ViewSpec {

  lazy val home: PtapHomeView                       = inject[PtapHomeView]
  implicit val mockConfigDecorator: ConfigDecorator = mock[ConfigDecorator]

  val taskCompletedMessage      = "It can take up to 10 days for completed tasks to be removed from the list."
  val welshTaskCompletedMessage =
    "Gall gymryd hyd at 10 diwrnod i’r tasgau sydd wedi’u cwblhau gael eu tynnu o’r rhestr."

  override implicit lazy val app: Application = localGuiceApplicationBuilder()
    .overrides(
      api.inject.bind[ConfigDecorator].toInstance(mockConfigDecorator),
      api.inject.bind[JourneyCacheRepository].toInstance(mock[JourneyCacheRepository])
    )
    .build()

  override def beforeEach(): Unit = {
    super.beforeEach()
    reset(mockConfigDecorator)
    when(mockConfigDecorator.defaultOrigin).thenReturn(Origin("PERTAX"))
    when(mockConfigDecorator.personalAccount).thenReturn("/personal-account")
    when(mockConfigDecorator.ptaNinoSaveUrl).thenReturn("/personal-account/national-insurance-number")
    when(mockConfigDecorator.getFeedbackSurveyUrl(any())).thenReturn("/feedback/url")
    when(mockConfigDecorator.shutterBannerParagraphCy).thenReturn("Welsh content")
    when(mockConfigDecorator.shutterBannerParagraphEn).thenReturn(
      "A number of services will be unavailable from 10pm on Friday 12 July to 7am Monday 15 July."
    )
    when(mockConfigDecorator.shutterBannerLinkTextCy).thenReturn("Welsh link")
    when(mockConfigDecorator.shutterBannerLinkTextEn).thenReturn("Find out more")
  }

  private val defaultSecondaryNav = SecondaryNavModel(
    classes = Some("govuk-!-margin-bottom-6"),
    items = Seq(
      TabModel(text = "Your tasks", href = Task.href(Some("?ptap=true")), notificationCount = Some(2)),
      TabModel(text = "Taxes and benefits", href = Tax.href(Some("?ptap=true")), current = true),
      TabModel(text = "HMRC news", href = News.href(Some("?ptap=true"))),
      TabModel(text = "Support", href = Support.href(Some("?ptap=true")))
    )
  )

  private def taskTabContent(
    cards: Seq[models.HmrcCardModel] = Seq.empty,
    headerId: String = "tab-content-header"
  ): CardContainerModel =
    CardContainerModel(
      defaultInset = Task.defaultInset(Some("true")),
      header = Task.cardContainerHeading,
      cards = cards,
      headerId = Some(headerId)
    )

  private def activityTabContent(
    cards: Seq[models.HmrcCardModel] = Seq.empty,
    headerId: String = "tab-content-header"
  ): CardContainerModel =
    CardContainerModel(
      defaultInset = Activity.defaultInset(Some("true")),
      header = Activity.cardContainerHeading,
      cards = cards,
      headerId = Some(headerId)
    )

  val homeViewModel: PtapHomeViewModel =
    PtapHomeViewModel(
      showUserResearchBanner = true,
      saUtr = None,
      breathingSpaceIndicator = true,
      alertBannerContent = None,
      name = None,
      secondaryNav = defaultSecondaryNav,
      tabContent = List(taskTabContent())
    )

  "Rendering PtapHomeView.scala.html" must {

    "show the users name and not 'Your account' when the user has details and is not a GG user" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      lazy val document: Document =
        asDocument(
          home(
            homeViewModel.copy(name = Some("Firstname Lastname"))
          ).toString
        )

      document.select("header.hmrc-page-heading h1").text mustBe "Personal tax account"
      document.select("header.hmrc-page-heading .govuk-caption-xl").text mustBe "Firstname Lastname"
    }

    "show the users name and not 'Your account' when the user has no details but is a GG user" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      lazy val document: Document =
        asDocument(
          home(
            homeViewModel.copy(name = Some("Firstname Lastname"))
          ).toString
        )

      document.select("header.hmrc-page-heading h1").text mustBe "Personal tax account"
      document.select("header.hmrc-page-heading .govuk-caption-xl").text mustBe "Firstname Lastname"
    }

    "show 'Your account' and not the users name when the user has no details and is not a GG user" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      lazy val document: Document =
        asDocument(home(homeViewModel).toString)

      document.select("header.hmrc-page-heading h1").text mustBe "Personal tax account"
      document.select("header.hmrc-page-heading .govuk-caption-xl").text mustBe "Your account"
    }

    "must not show the UTR if the user is not a self assessment user" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())

      val view = home(homeViewModel).toString

      view must not contain messages("label.home_page.utr")
    }

    "must show the UTR if the user is a self assessment user" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val utr                                                       = new SaUtrGenerator().nextSaUtr.utr
      val view                                                      = home(homeViewModel.copy(saUtr = Some(utr))).toString

      view must include(messages("label.home_page.utr"))
      view must include(utr)
    }

    "show the alert banner if there is some alert content" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      val viewModelWithAlert =
        homeViewModel.copy(
          alertBannerContent = Some(PtapAlertBanner(Html("something to alert")))
        )

      val view = Jsoup.parse(home(viewModelWithAlert).toString)

      view.getElementById("alert-banner") must not be null
      view.toString                       must include("something to alert")
    }

    "not show the alert banner if no alert content" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val view                                                      = Jsoup.parse(home(homeViewModel).toString)

      view.getElementById("alert-banner") mustBe null
    }

    "must render SecondaryNav with the correct tab content" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val doc: Document                                             = asDocument(home(homeViewModel).toString())

      doc.select("nav.x-govuk-secondary-navigation").size mustBe 1
      doc.select("ul.x-govuk-secondary-navigation__list").size mustBe 1
      doc.select("a.x-govuk-secondary-navigation__link").size mustBe 4

      doc.select("a[href=/personal-account].x-govuk-secondary-navigation__link")                    must not be null
      doc.select("a[href=/personal-account/taxes-and-benefits].x-govuk-secondary-navigation__link") must not be null
      doc.select("a[href=/personal-account/hmrc-news].x-govuk-secondary-navigation__link")          must not be null
      doc.select("a[href=/personal-account/support].x-govuk-secondary-navigation__link")            must not be null
    }

    "render the Your tasks heading for Task tab content" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val doc                                                       = asDocument(home(homeViewModel).toString)
      val header                                                    = doc.getElementById("tab-content-header")
      header.tagName() mustBe "h2"
      header.text() mustBe "Your tasks"
    }

    "render task cards from fixtures when provided" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val viewModel                                                 = homeViewModel.copy(tabContent = List(taskTabContent(HmrcCardModelFixtures.taskCards)))
      val doc                                                       = asDocument(home(viewModel).toString)
      doc.select(".hmrc-card").size() mustBe 2
      doc.select("h3.hmrc-card__heading").size() mustBe 2
      doc.select(".hmrc-card__heading").text() must include("You owe tax for 2023-24")
      doc.select(".hmrc-card__heading").text() must include("HMRC owes you a refund for 2022-23")
    }

    Seq(
      ("English", HmrcCardModelFixtures.underpaymentEnglish, "Your tasks"),
      ("English without a sent date", HmrcCardModelFixtures.underpaymentEnglish.copy(dateText = None), "Your tasks"),
      ("Welsh", HmrcCardModelFixtures.underpaymentWelsh, "Eich tasgau")
    ).foreach { case (language, task, heading) =>
      s"render the P800 payment choice once in $language and exclude its activity from the task count" in {
        val userRequest  = buildUserRequest(request = FakeRequest())
        val lang         = if language == "Welsh" then welshMessages else messages
        val tasksService = mock[TasksService]
        val event        = task.copy(title = "P800 activity", activityType = viewmodels.ActivityType.Event)
        when(tasksService.getListOfTasks(any(), any())).thenReturn(Future.successful(Seq(task, event)))
        val cards        = new TabContentService(tasksService).getTaskAndTabCards(Task)(userRequest, lang).futureValue
        val nav          = defaultSecondaryNav.copy(items = defaultSecondaryNav.items.map { item =>
          if item.href == Task.href(Some("?ptap=true")) then
            item.copy(text = heading, current = true, notificationCount = Some(cards.taskCount))
          else item.copy(current = false)
        })
        val content      = taskTabContent(cards.tabCards).copy(
          defaultInset = Task.defaultInset(Some("true"))(lang),
          header = Task.cardContainerHeading(lang)
        )
        val model        = homeViewModel.copy(secondaryNav = nav, tabContent = List(content))
        val doc          = asDocument(home(model)(userRequest, lang).toString)

        doc.getElementById("tab-content-header").text() mustBe heading
        doc.select(".hmrc-notification-badge").text() mustBe "1"
        doc.select(".hmrc-card").size() mustBe 1
        doc.select(".hmrc-card__heading a").text() mustBe task.title
        doc.select(".hmrc-card__heading a").attr("href") mustBe "/tax-you-paid/2023-2024/paid-too-little"
        doc.select(".hmrc-card > .govuk-body").text() mustBe task.hintText.get
        Option(doc.selectFirst(".hmrc-card .govuk-hint")).map(_.text()) mustBe task.dateText
        doc.select(".hmrc-card .govuk-tag").size() mustBe 0
      }
    }

    "render the P800 tax overpayment task in English" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val viewModel                                                 = homeViewModel.copy(
        secondaryNav = defaultSecondaryNav.copy(
          items = defaultSecondaryNav.items.map { item =>
            if item.href == Task.href(Some("?ptap=true")) then item.copy(current = true, notificationCount = Some(1))
            else item.copy(current = false)
          }
        ),
        tabContent = List(taskTabContent(Seq(HmrcCardModelFixtures.p800OverpaymentTaskEnglish)))
      )
      val doc                                                       = asDocument(home(viewModel).toString)

      doc.getElementById("tab-content-header").text() mustBe "Your tasks"
      doc.select(".hmrc-notification-badge").text() mustBe "1"
      doc.select(".hmrc-card").size() mustBe 1
      doc.select(".hmrc-card__heading a").text() mustBe "PAYE 2023 to 2024: Claim your tax refund"
      doc.select(".hmrc-card__heading a").attr("href") mustBe "/tax-you-paid/2023-2024/paid-too-much"
      doc.select(".hmrc-card > .govuk-body").text() mustBe "You paid too much tax. HMRC owes you £84.23."
      doc.select(".hmrc-card .govuk-hint").text() mustBe "Sent 18 September 2024"
      doc.select(".hmrc-card .govuk-tag").size() mustBe 0
    }

    "render the P800 tax overpayment task in Welsh" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val viewModel                                                 = homeViewModel.copy(
        secondaryNav = defaultSecondaryNav.copy(
          items = defaultSecondaryNav.items.map { item =>
            if item.href == Task.href(Some("?ptap=true")) then
              item.copy(text = "Eich tasgau", current = true, notificationCount = Some(1))
            else item.copy(current = false)
          }
        ),
        tabContent = List(
          CardContainerModel(
            defaultInset = Task.defaultInset(Some("true"))(welshMessages),
            header = Some("Eich tasgau"),
            cards = Seq(HmrcCardModelFixtures.p800OverpaymentTaskWelsh),
            headerId = Some("tab-content-header")
          )
        )
      )
      val doc                                                       = asDocument(home(viewModel)(userRequest, welshMessages).toString)

      doc.getElementById("tab-content-header").text() mustBe "Eich tasgau"
      doc.select(".hmrc-notification-badge").text() mustBe "1"
      doc.select(".hmrc-card").size() mustBe 1
      doc.select(".hmrc-card__heading a").text() mustBe "TWE 2023 i 2024: Hawlio’ch ad-daliad treth"
      doc.select(".hmrc-card__heading a").attr("href") mustBe "/tax-you-paid/2023-2024/paid-too-much"
      doc.select(".hmrc-card > .govuk-body").text() mustBe
        "Rydych wedi talu gormod o dreth. Mae ar CThEF £84.23 i chi."
      doc.select(".hmrc-card .govuk-hint").text() mustBe "Wedi’i anfon 18 Medi 2024"
      doc.select(".hmrc-card .govuk-tag").size() mustBe 0
    }

    "render the task count badge on the tasks tab nav item" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val doc                                                       = asDocument(home(homeViewModel).toString)
      doc.select(".hmrc-notification-badge").text() mustBe "2"
    }

    "render the Recent activity heading with Activity cards" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      when(mockFeatureFlagService.get(PtapActivityTabToggle))
        .thenReturn(Future.successful(FeatureFlag(PtapActivityTabToggle, isEnabled = true)))
      val activityNav                                               = defaultSecondaryNav.copy(
        items = defaultSecondaryNav.items.map(i => i.copy(current = i.href == Activity.href()))
      )
      val doc                                                       = asDocument(
        home(
          homeViewModel.copy(
            secondaryNav = activityNav,
            tabContent = List(activityTabContent(HmrcCardModelFixtures.activityCards))
          )
        ).toString
      )
      val header                                                    = doc.getElementById("tab-content-header")
      header.tagName() mustBe "h2"
      header.text() mustBe "Recent activity"
      doc.select("ul.hmrc-card__container").attr("aria-labelledby") mustBe "tab-content-header"
      doc.select(".hmrc-card").size() mustBe 2
      doc.select("h3.hmrc-card__heading").size() mustBe 2
      doc.select(".hmrc-card__heading").text() must include("Tax code change")
    }

    "render accessible card containers labelled by their headings" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val viewModel                                                 = homeViewModel.copy(
        tabContent = List(
          taskTabContent(HmrcCardModelFixtures.taskCards, headerId = "tasks-content-header"),
          activityTabContent(HmrcCardModelFixtures.activityCards, headerId = "activity-content-header")
        )
      )
      val doc                                                       = asDocument(home(viewModel).toString)
      val containers                                                = doc.select("ul.hmrc-card__container")
      containers.size() mustBe 2
      doc
        .select(".hmrc-card")
        .size() mustBe HmrcCardModelFixtures.taskCards.size + HmrcCardModelFixtures.activityCards.size
      containers.get(0).attr("aria-labelledby") mustBe "tasks-content-header"
      containers.get(1).attr("aria-labelledby") mustBe "activity-content-header"
      doc.getElementById("tasks-content-header").text() mustBe "Your tasks"
      doc.getElementById("activity-content-header").text() mustBe "Recent activity"
      doc.select(".hmrc-card__heading").text() must include("You owe tax for 2023-24")
      doc.select(".hmrc-card__heading").text() must include("Tax code change")
    }

    "render breathing space indicator when enabled" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val doc                                                       = asDocument(home(homeViewModel).toString)
      doc.text() must include("BREATHING SPACE")
    }

    "not render breathing space indicator when disabled" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val doc                                                       = asDocument(home(homeViewModel.copy(breathingSpaceIndicator = false)).toString)
      doc.text() must not include "BREATHING SPACE"
    }
    "show the default inset text when the Your tasks tab is selected." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val doc                                                       = asDocument(home(homeViewModel).toString)

      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1

      val first_line = placeholder_text.select("p.govuk-body")
      first_line.text() mustBe "This page only shows refunds and taxes you owe for Pay As You Earn (PAYE)."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Why are my other tasks not listed here?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "We are currently redesigning the personal tax account to make it more personalised to you. More services will be added over time. For now, you will be notified to check your Messages for any communications from other HMRC online services, or you can go to Taxes and benefits to access the services."

    }
    "show the default inset text when the Recent activity tab is selected." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val activityNav                                               = defaultSecondaryNav.copy(
        items = defaultSecondaryNav.items.map(i => i.copy(current = i.href == Activity.href()))
      )
      val viewModel                                                 = homeViewModel.copy(
        secondaryNav = activityNav,
        tabContent = List(activityTabContent(HmrcCardModelFixtures.activityCards))
      )
      val doc                                                       = asDocument(home(viewModel).toString)
      val placeholder_text                                          = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1
      val first_line                                                = placeholder_text.select("p.govuk-body")
      first_line
        .text() mustBe "This page shows a list of completed tasks and actions. It may take a few days for activity to show."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Why can’t I see all my activity?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "You can only view activity for Pay As You Earn (PAYE) and changes to your tax code. As we continue to improve the personal tax account, you will be able to view recent activity from other HMRC online services over time. For other services, go to Taxes and benefits."

    }
    "show the default inset text when the Your tasks tab is selected and there are no cards to load." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val viewModel                                                 = homeViewModel.copy(tabContent = List(taskTabContent()))
      val doc                                                       = asDocument(home(viewModel).toString)

      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1

      val first_line = placeholder_text.select("p.govuk-body").asList().get(0)
      first_line.text() mustBe "This page only shows refunds and taxes you owe for Pay As You Earn (PAYE)."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Why are my other tasks not listed here?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "We are currently redesigning the personal tax account to make it more personalised to you. More services will be added over time. For now, you will be notified to check your Messages for any communications from other HMRC online services, or you can go to Taxes and benefits to access the services."

    }
    "show the default inset text when the Recent activity tab is selected and there are no cards to load." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())

      when(mockFeatureFlagService.get(PtapActivityTabToggle))
        .thenReturn(Future.successful(FeatureFlag(PtapActivityTabToggle, isEnabled = true)))

      val activityNav      = defaultSecondaryNav.copy(
        items = defaultSecondaryNav.items.map(i => i.copy(current = i.href == Activity.href()))
      )
      val viewModel        = homeViewModel.copy(secondaryNav = activityNav, tabContent = List(activityTabContent()))
      val doc              = asDocument(home(viewModel).toString)
      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1
      val first_line       = placeholder_text.select("p.govuk-body")
      first_line
        .text() mustBe "This page shows a list of completed tasks and actions. It may take a few days for activity to show."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Why can’t I see all my activity?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "You can only view activity for Pay As You Earn (PAYE) and changes to your tax code. As we continue to improve the personal tax account, you will be able to view recent activity from other HMRC online services over time. For other services, go to Taxes and benefits."

    }

    "show the default inset text in welsh, when the Your tasks tab is selected." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val welshModel: PtapHomeViewModel                             = PtapHomeViewModel(
        showUserResearchBanner = true,
        saUtr = None,
        breathingSpaceIndicator = true,
        alertBannerContent = None,
        name = None,
        secondaryNav = defaultSecondaryNav,
        tabContent = List(
          CardContainerModel(
            defaultInset = Task.defaultInset(Some("true"))(welshMessages),
            cards = HmrcCardModelFixtures.activityCards,
            cardHeadingLevel = "h2",
            listAriaLabel = Some("Your tasks")
          )
        )
      )
      val doc                                                       = asDocument(home(welshModel)(userRequest, welshMessages).toString)

      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1

      val first_line = placeholder_text.select("p.govuk-body")
      first_line
        .text() mustBe "Mae’r dudalen hon yn dangos ad-daliadau a threthi sydd arnoch ar gyfer Talu Wrth Ennill (TWE) yn unig."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Pam nad yw fy nhasgau eraill wedi’u rhestru yma?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "Rydym wrthi’n ailddylunio’r cyfrif treth personol er mwyn ei wneud yn fwy personol i chi. Bydd rhagor o wasanaethau yn cael eu hychwanegu dros amser. Am y tro, byddwch yn cael hysbysiad yn gofyn i chi wirio’ch Negeseuon am unrhyw ohebiaeth gan wasanaethau ar-lein eraill sydd gan CThEF. Fel arall, gallwch gael mynediad at y gwasanaethau drwy fynd at y dudalen ynghylch Trethi a budd-daliadau."
    }

    "show the default inset text in welsh when the Your tasks tab is selected and there are no cards to load." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())
      val welshModel: PtapHomeViewModel                             = PtapHomeViewModel(
        showUserResearchBanner = true,
        saUtr = None,
        breathingSpaceIndicator = true,
        alertBannerContent = None,
        name = None,
        secondaryNav = defaultSecondaryNav,
        tabContent = List(
          CardContainerModel(
            defaultInset = Task.defaultInset(Some("true"))(welshMessages),
            cards = Seq.empty,
            cardHeadingLevel = "h2",
            listAriaLabel = Some("Your tasks")
          )
        )
      )
      val doc                                                       = asDocument(home(welshModel)(userRequest, welshMessages).toString)

      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1

      val first_line = placeholder_text.select("p.govuk-body")
      first_line
        .text() mustBe "Mae’r dudalen hon yn dangos ad-daliadau a threthi sydd arnoch ar gyfer Talu Wrth Ennill (TWE) yn unig."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Pam nad yw fy nhasgau eraill wedi’u rhestru yma?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "Rydym wrthi’n ailddylunio’r cyfrif treth personol er mwyn ei wneud yn fwy personol i chi. Bydd rhagor o wasanaethau yn cael eu hychwanegu dros amser. Am y tro, byddwch yn cael hysbysiad yn gofyn i chi wirio’ch Negeseuon am unrhyw ohebiaeth gan wasanaethau ar-lein eraill sydd gan CThEF. Fel arall, gallwch gael mynediad at y gwasanaethau drwy fynd at y dudalen ynghylch Trethi a budd-daliadau."
    }
    "show the default inset text in welsh when the Recent activity tab is selected" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())

      val activityNav                   = defaultSecondaryNav.copy(
        items = defaultSecondaryNav.items.map(i => i.copy(current = i.href == Activity.href()))
      )
      val welshModel: PtapHomeViewModel = PtapHomeViewModel(
        showUserResearchBanner = true,
        saUtr = None,
        breathingSpaceIndicator = true,
        alertBannerContent = None,
        name = None,
        secondaryNav = activityNav,
        tabContent = List(
          CardContainerModel(
            defaultInset = Activity.defaultInset(Some("true"))(welshMessages),
            cards = HmrcCardModelFixtures.activityCards,
            cardHeadingLevel = "h2",
            listAriaLabel = Some("Recent activity")
          )
        )
      )
      val doc                           = asDocument(home(welshModel)(userRequest, welshMessages).toString)

      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1

      val first_line = placeholder_text.select("p.govuk-body")
      first_line
        .text() mustBe "Mae’r dudalen hon yn dangos rhestr o dasgau a chamau sydd wedi’u cwblhau. Gall gymryd rhai diwrnodau i’r gweithgarwch ymddangos."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Pam na allaf weld fy holl weithgarwch?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "Dim ond gweithgarwch sy’n ymwneud â Thalu Wrth Ennill (TWE) a newidiadau i’ch cod treth y gallwch ei weld. Wrth i ni barhau i wella’r cyfrif treth personol, byddwch yn gallu edrych dros weithgarwch diweddar o wasanaethau ar-lein eraill CThEF. Ar gyfer gwasanaethau eraill, ewch i’r adran ynghylch Trethi a budd-daliadau."
    }
    "show the default inset text in welsh when the Recent activity tab is selected and there are no cards to load." in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] = buildUserRequest(request = FakeRequest())

      val activityNav                   = defaultSecondaryNav.copy(
        items = defaultSecondaryNav.items.map(i => i.copy(current = i.href == Activity.href()))
      )
      val welshModel: PtapHomeViewModel = PtapHomeViewModel(
        showUserResearchBanner = true,
        saUtr = None,
        breathingSpaceIndicator = true,
        alertBannerContent = None,
        name = None,
        secondaryNav = activityNav,
        tabContent = List(
          CardContainerModel(
            defaultInset = Activity.defaultInset(Some("true"))(welshMessages),
            cards = Seq.empty,
            cardHeadingLevel = "h2",
            listAriaLabel = Some("Recent activity")
          )
        )
      )
      val doc                           = asDocument(home(welshModel)(userRequest, welshMessages).toString)

      val placeholder_text = doc
        .select("div.govuk-grid-column-two-thirds")
        .select("div.govuk-inset-text")
      placeholder_text.size mustBe 1
      placeholder_text.select("p.govuk-body").size mustBe 1

      val first_line = placeholder_text.select("p.govuk-body")
      first_line
        .text() mustBe "Mae’r dudalen hon yn dangos rhestr o dasgau a chamau sydd wedi’u cwblhau. Gall gymryd rhai diwrnodau i’r gweithgarwch ymddangos."

      val details = doc.select("div.govuk-grid-column-two-thirds").select("details.govuk-details")
      val summary = details.select("summary.govuk-details__summary")
      summary.text() mustBe "Pam na allaf weld fy holl weithgarwch?"

      val details_text = details.select("p.govuk-details__text")
      val link1        = details_text.select("a[href=/personal-account/messages].govuk-link")
      val link2        = details_text.select("a[href=/personal-account?ptap=true].govuk-link")
      link1.text() must not be null
      link2.text() must not be null
      details_text
        .text() mustBe "Dim ond gweithgarwch sy’n ymwneud â Thalu Wrth Ennill (TWE) a newidiadau i’ch cod treth y gallwch ei weld. Wrth i ni barhau i wella’r cyfrif treth personol, byddwch yn gallu edrych dros weithgarwch diweddar o wasanaethau ar-lein eraill CThEF. Ar gyfer gwasanaethau eraill, ewch i’r adran ynghylch Trethi a budd-daliadau."
    }
    "render task completed message when enabled" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      val viewModel = homeViewModel.copy(
        showTaskCompletedMessage = true,
        tabContent = List(taskTabContent(HmrcCardModelFixtures.taskCards))
      )
      val doc       = asDocument(home(viewModel).toString)
      doc.text() must include(taskCompletedMessage)
    }

    "not render task completed message when disabled" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      val viewModel = homeViewModel.copy(
        showTaskCompletedMessage = false,
        tabContent = List(taskTabContent(HmrcCardModelFixtures.taskCards))
      )
      val doc       = asDocument(home(viewModel).toString)
      doc.text() must not include taskCompletedMessage
    }

    "render task completed message in Welsh" in {
      implicit val userRequest: UserRequest[AnyContentAsEmpty.type] =
        buildUserRequest(request = FakeRequest())

      val viewModel = homeViewModel.copy(
        showTaskCompletedMessage = true,
        tabContent = List(taskTabContent(HmrcCardModelFixtures.taskCards))
      )
      val doc       = asDocument(home(viewModel)(userRequest, welshMessages).toString)
      doc.text() must include(welshTaskCompletedMessage)
    }
  }
}
