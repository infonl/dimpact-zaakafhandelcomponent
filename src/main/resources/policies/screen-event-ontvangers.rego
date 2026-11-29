#
# SPDX-FileCopyrightText: 2026 INFO.nl
# SPDX-License-Identifier: EUPL-1.2+
#

# Which of the connected users may receive a screen event. It evaluates the lezen rule of the
# zaak, taak or document policy, or a werklijst right, once per user, so that a screen event
# reaches exactly the users who may read its resource. It adds no rules of its own.
#
# When updating this file, please make sure to also update the policy documentation
# in ~/docs/solution-architecture/accessControlPolicies.md
#
package net.atos.zac.screenevent

import data.net.atos.zac.document
import data.net.atos.zac.taak
import data.net.atos.zac.werklijst
import data.net.atos.zac.zaak

object_for(user) := object.union(
    input.object,
    {"loggedInUserIsGeautoriseerdeMedewerker": user.id in input.geautoriseerdeMedewerkers},
)

ontvangers contains user.id if {
    input.soort == "zaak"
    some user in input.users
    zaak.lezen with input.user as user with input.zaak as object_for(user)
}

ontvangers contains user.id if {
    input.soort == "taak"
    some user in input.users
    taak.lezen with input.user as user with input.taak as object_for(user)
}

ontvangers contains user.id if {
    input.soort == "document"
    some user in input.users
    document.lezen with input.user as user with input.document as object_for(user)
}

ontvangers contains user.id if {
    input.soort == "werklijst"
    some user in input.users
    werklijst.werklijst_rechten[input.werklijstRecht] with input.user as user
}
