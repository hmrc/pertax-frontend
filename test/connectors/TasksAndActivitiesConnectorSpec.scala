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

package connectors

import com.github.tomakehurst.wiremock.client.WireMock.{equalTo, matching, postRequestedFor, urlEqualTo}
import play.api.Application
import play.api.i18n.Lang
import models.TagColour
import testUtils.{HmrcCardModelFixtures, WireMockHelper}
import uk.gov.hmrc.http.{Authorization, HeaderCarrier, UpstreamErrorResponse}
import viewmodels.{ActivityType, Task, TaskStatus}

class TasksAndActivitiesConnectorSpec extends ConnectorSpec with WireMockHelper {

  private val url         = "/pta-tasks-and-events/retrieve-tasks-and-events"
  private val requestBody =
    s"""{"userId":"${generatedNino.nino}","serviceList":["p800","p2"]}"""

  override implicit lazy val app: Application = app(
    Map(
      "microservice.services.pta-tasks-and-events.port"                  -> server.port(),
      "microservice.services.pta-tasks-and-events.timeoutInMilliseconds" -> 5000
    )
  )

  private def connector: TasksAndActivitiesConnector = app.injector.instanceOf[TasksAndActivitiesConnector]

  private val response =
    """
      |{
      |  "cards": [
      |    {
      |      "activityType": "task",
      |      "en": {
      |        "header": "PAYE 2023 to 2024: Claim your tax refund",
      |        "body": "You paid too much tax. HMRC owes you £84.23.",
      |        "url": "/tax-you-paid/2023-2024/paid-too-much",
      |        "hint": "Sent 18 September 2024"
      |      },
      |      "cy": {
      |        "header": "TWE 2023 i 2024: Hawlio’ch ad-daliad treth",
      |        "body": "Rydych wedi talu gormod o dreth. Mae ar CThEF £84.23 i chi.",
      |        "url": "/tax-you-paid/2023-2024/paid-too-much",
      |        "hint": "Wedi’i anfon 18 Medi 2024"
      |      }
      |    }
      |  ]
      |}
      |""".stripMargin

  private val underpaymentResponse =
    """{"cards":[{"activityType":"task",
      |  "en":{
      |    "header":"PAYE 2023 to 2024: Choose how to pay your underpaid tax",
      |    "body":"You paid too little tax and owe HMRC £84.23. You can pay now or we can take it from your pay in 12 monthly instalments.",
      |    "url":"/tax-you-paid/2023-2024/paid-too-little",
      |    "hint":"Sent 18 September 2024"
      |  },
      |  "cy":{
      |    "header":"TTWE 2023 i 2024: Dewiswch sut i dalu’ch treth a dandalwyd",
      |    "body":"Rydych chi wedi talu rhy ychydig o dreth ac mae arnoch £84.23 i CThEF. Gallwch dalu nawr neu gallwn ei gymryd o’ch cyflog mewn 12 rhandaliad misol.",
      |    "url":"/tax-you-paid/2023-2024/paid-too-little",
      |    "hint":"Anfonwyd 18 Medi 2024"
      |  }
      |}]}""".stripMargin

  "getTasks" must {
    "preserve the P800 underpayment choice in the requested language" in {
      stubPost(url, OK, Some(requestBody), Some(underpaymentResponse))
      connector.getTasks(generatedNino, Lang("en")).value.futureValue mustBe Right(
        Seq(HmrcCardModelFixtures.underpaymentEnglish)
      )
      connector.getTasks(generatedNino, Lang("cy")).value.futureValue mustBe Right(
        Seq(HmrcCardModelFixtures.underpaymentWelsh)
      )
    }

    "post the user and requested domains and return English card content" in {
      stubPost(url, OK, Some(requestBody), Some(response))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result mustBe Right(
        Seq(
          Task(
            "PAYE 2023 to 2024: Claim your tax refund",
            TaskStatus.Incomplete,
            Some("/tax-you-paid/2023-2024/paid-too-much"),
            Some("You paid too much tax. HMRC owes you £84.23."),
            Some("Sent 18 September 2024"),
            ActivityType.Task,
            None
          )
        )
      )
      server.verify(postRequestedFor(urlEqualTo(url)))
    }

    "return Welsh card content when Welsh is selected" in {
      stubPost(url, OK, Some(requestBody), Some(response))

      val result = connector.getTasks(generatedNino, Lang("cy")).value.futureValue

      result mustBe Right(
        Seq(
          Task(
            "TWE 2023 i 2024: Hawlio’ch ad-daliad treth",
            TaskStatus.Incomplete,
            Some("/tax-you-paid/2023-2024/paid-too-much"),
            Some("Rydych wedi talu gormod o dreth. Mae ar CThEF £84.23 i chi."),
            Some("Wedi’i anfon 18 Medi 2024"),
            ActivityType.Task,
            None
          )
        )
      )
    }

    "forward the user's authorisation to the Tasks and Activities service" in {
      stubPost(url, OK, Some(requestBody), Some(response))
      val authorisedHeaderCarrier = HeaderCarrier(
        authorization = Some(Authorization("Bearer test-token"))
      )

      connector.getTasks(generatedNino, Lang("en"))(authorisedHeaderCarrier, ec).value.futureValue

      server.verify(
        postRequestedFor(urlEqualTo(url))
          .withHeader(AUTHORIZATION, equalTo("Bearer test-token"))
      )
    }

    "send correlationId header to Tasks and Events" in {
      stubPost(url, OK, Some(requestBody), Some(response))

      connector.getTasks(generatedNino, Lang("en")).value.futureValue

      server.verify(
        postRequestedFor(urlEqualTo(url))
          .withHeader(
            "correlationId",
            matching(
              "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}"
            )
          )
      )
    }

    "return an empty sequence when the service returns no cards" in {
      stubPost(url, OK, Some(requestBody), Some("""{"cards": []}"""))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result mustBe Right(Seq.empty)
    }

    "return event metadata and allow the URL to be absent" in {
      val eventResponse =
        """
          |{
          |  "cards": [
          |    {
          |      "activityType": "event",
          |      "en": {
          |        "header": "Your tax calculation",
          |        "body": "You paid too little tax.",
          |        "hint": "Updated 1 July 2026",
          |        "dateTag": "govuk-tag--green"
          |      },
          |      "cy": {
          |        "header": "Eich cyfrifiad treth",
          |        "body": "Gwnaethoch dalu rhy ychydig o dreth.",
          |        "hint": "Diweddarwyd 1 Gorffennaf 2026",
          |        "dateTag": "govuk-tag--green"
          |      }
          |    }
          |  ]
          |}
          |""".stripMargin
      stubPost(url, OK, Some(requestBody), Some(eventResponse))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result mustBe Right(
        Seq(
          Task(
            title = "Your tax calculation",
            status = TaskStatus.Incomplete,
            href = None,
            hintText = Some("You paid too little tax."),
            dateText = Some("Updated 1 July 2026"),
            activityType = ActivityType.Event,
            dateTag = Some(TagColour.Green)
          )
        )
      )
    }

    "accept cards with no body, such as P2 tax code change events" in {
      val p2Response =
        """
          |{
          |  "cards": [
          |    {
          |      "activityType": "event",
          |      "en": {
          |        "header": "Your tax code for Example Employer will change from 6 April 2027",
          |        "url": "/paye/next-tax-year/tax-code-change?lang=en&id=12345",
          |        "hint": "Issued 2 February 2027"
          |      },
          |      "cy": {
          |        "header": "Bydd eich cod treth ar gyfer Example Employer yn newid o 6 Ebrill 2027 ymlaen",
          |        "url": "/paye/next-tax-year/tax-code-change?lang=cy&id=12345",
          |        "hint": "Cyhoeddwyd 2 Chwefror 2027"
          |      }
          |    }
          |  ]
          |}
          |""".stripMargin
      stubPost(url, OK, Some(requestBody), Some(p2Response))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result mustBe Right(
        Seq(
          Task(
            title = "Your tax code for Example Employer will change from 6 April 2027",
            status = TaskStatus.Incomplete,
            href = Some("/paye/next-tax-year/tax-code-change?lang=en&id=12345"),
            hintText = None,
            dateText = Some("Issued 2 February 2027"),
            activityType = ActivityType.Event,
            dateTag = None
          )
        )
      )
    }

    "ignore unsupported date tag values" in {
      val unsupportedTagResponse = response.replace(
        "\"hint\": \"Sent 18 September 2024\"",
        "\"hint\": \"Sent 18 September 2024\", \"dateTag\": \"arbitrary-css-class\""
      )
      stubPost(url, OK, Some(requestBody), Some(unsupportedTagResponse))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result.map(_.head.dateTag) mustBe Right(None)
    }

    "accept responses with no date tag" in {
      stubPost(url, OK, Some(requestBody), Some(response))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result.map(_.head.dateTag) mustBe Right(None)
    }

    List(BAD_REQUEST, INTERNAL_SERVER_ERROR, NOT_FOUND).foreach { statusCode =>
      s"return an UpstreamErrorResponse when $statusCode is returned" in {
        stubPost(url, statusCode, Some(requestBody), Some("""{"reason":"failed"}"""))

        val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

        result mustBe a[Left[UpstreamErrorResponse, _]]
      }
    }

    "return an UpstreamErrorResponse when the response cannot be parsed" in {
      stubPost(url, OK, Some(requestBody), Some("""{"cards": [{"en": {}}]}"""))

      val result = connector.getTasks(generatedNino, Lang("en")).value.futureValue

      result mustBe a[Left[UpstreamErrorResponse, _]]
      result.swap.exists(_.statusCode == BAD_GATEWAY) mustBe true
    }
  }
}
