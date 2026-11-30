#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#

# Which of the connected users may receive a screen event. The input holds one vraag per zaak or
# werklijst right that the event concerns; a user receives the event when any vraag lets them read it.
# A vraag evaluates the lezen rule of the zaak, taak or document policy, or a werklijst right, once per
# user, so that a screen event reaches exactly the users who may read its resource with one evaluation.
# It adds no rules of its own.
#
# When updating this file, please make sure to also update the policy documentation
# in ~/docs/solution-architecture/accessControlPolicies.md
#
package net.atos.zac.screenevent

import data.net.atos.zac.document
import data.net.atos.zac.taak
import data.net.atos.zac.werklijst
import data.net.atos.zac.zaak

object_for(vraag, user) := object.union(
    vraag.object,
    {"loggedInUserIsGeautoriseerdeMedewerker": user.id in vraag.geautoriseerdeMedewerkers},
)

ontvangers contains user.id if {
    some vraag in input.vragen
    vraag.soort == "ZAAK"
    some user in vraag.users
    zaak.lezen with input.user as user with input.zaak as object_for(vraag, user)
}

ontvangers contains user.id if {
    some vraag in input.vragen
    vraag.soort == "TAAK"
    some user in vraag.users
    taak.lezen with input.user as user with input.taak as object_for(vraag, user)
}

ontvangers contains user.id if {
    some vraag in input.vragen
    vraag.soort == "DOCUMENT"
    some user in vraag.users
    document.lezen with input.user as user with input.document as object_for(vraag, user)
}

ontvangers contains user.id if {
    some vraag in input.vragen
    vraag.soort == "WERKLIJST"
    some user in vraag.users
    werklijst.werklijst_rechten[vraag.werklijstRecht] with input.user as user
}
