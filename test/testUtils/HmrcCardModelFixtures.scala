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

package testUtils

import models.{CardBody, CardHeading, CardHint, CardType, HmrcCardModel}
import play.twirl.api.Html
import viewmodels.{Task, TaskStatus}

object HmrcCardModelFixtures {

  val underpaymentEnglish: Task = Task(
    title = "PAYE 2023 to 2024: Choose how to pay your underpaid tax",
    status = TaskStatus.Incomplete,
    href = Some("/tax-you-paid/2023-2024/paid-too-little"),
    hintText = Some(
      "You paid too little tax and owe HMRC £84.23. You can pay now or we can take it from your pay in 12 monthly instalments."
    ),
    dateText = Some("Sent 18 September 2024")
  )

  val underpaymentWelsh: Task = underpaymentEnglish.copy(
    title = "TTWE 2023 i 2024: Dewiswch sut i dalu’ch treth a dandalwyd",
    hintText = Some(
      "Rydych chi wedi talu rhy ychydig o dreth ac mae arnoch £84.23 i CThEF. Gallwch dalu nawr neu gallwn ei gymryd o’ch cyflog mewn 12 rhandaliad misol."
    ),
    dateText = Some("Anfonwyd 18 Medi 2024")
  )

  val taskCard1: HmrcCardModel = HmrcCardModel(
    cardType = CardType.BasicCard,
    heading = CardHeading(text = "You owe tax for 2023-24", url = Some("/tax-calc"), opensNewTab = false),
    body = None,
    hint = None
  )

  val taskCard2: HmrcCardModel = HmrcCardModel(
    cardType = CardType.BasicCard,
    heading = CardHeading(text = "HMRC owes you a refund for 2022-23", url = Some("/tax-calc"), opensNewTab = false),
    body = None,
    hint = None
  )

  val activityCard1: HmrcCardModel = HmrcCardModel(
    cardType = CardType.BasicCard,
    heading = CardHeading(text = "Tax code change", url = Some("/check-income-tax"), opensNewTab = false),
    body = None,
    hint = None
  )

  val activityCard2: HmrcCardModel = HmrcCardModel(
    cardType = CardType.BasicCard,
    heading = CardHeading(text = "Payment received", url = Some("/check-income-tax"), opensNewTab = false),
    body = None,
    hint = None
  )

  val p800OverpaymentTaskEnglish: HmrcCardModel = HmrcCardModel(
    cardType = CardType.BasicCard,
    heading = CardHeading(
      text = "PAYE 2023 to 2024: Claim your tax refund",
      url = Some("/tax-you-paid/2023-2024/paid-too-much"),
      opensNewTab = false
    ),
    body = Some(CardBody(Html("You paid too much tax. HMRC owes you £84.23."))),
    hint = Some(CardHint(Html("Sent 18 September 2024"), None))
  )

  val p800OverpaymentTaskWelsh: HmrcCardModel = HmrcCardModel(
    cardType = CardType.BasicCard,
    heading = CardHeading(
      text = "TWE 2023 i 2024: Hawlio’ch ad-daliad treth",
      url = Some("/tax-you-paid/2023-2024/paid-too-much"),
      opensNewTab = false
    ),
    body = Some(CardBody(Html("Rydych wedi talu gormod o dreth. Mae ar CThEF £84.23 i chi."))),
    hint = Some(CardHint(Html("Wedi’i anfon 18 Medi 2024"), None))
  )

  val taskCards: Seq[HmrcCardModel] = Seq(taskCard1, taskCard2)

  val activityCards: Seq[HmrcCardModel] = Seq(activityCard1, activityCard2)
}
