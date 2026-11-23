package org.teEcclesia.identity.api.dto.request

data class ApproveUserRequest(
    val customCode: String? = null,
    val updateProfileData: RegisterRequest? = null,
    val deaconsSchoolRecord: DeaconsSchoolRecordRequest? = null,
    val deaconsSchoolLevelId: Long? = null,
    val deaconsSchoolYearId: Long? = null,
    val deaconsYearsCounter: Int? = null,
    val deleteImage: Boolean? = false,
    val deleteIdentityDocument: Boolean? = false,
    val deleteOrdinationCertificate: Boolean? = false,
    val deleteDeaconsSchoolLevel: Boolean? = false,
    val deleteDeaconsSchoolYear: Boolean? = false
)
