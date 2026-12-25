package com.vknxworks.homectrl.data.ha

import okhttp3.Response

/**
 * After a 301, 302 or 303 OkHttp asks the new address with a GET. When a change was sent with [method], such an answer
 * says nothing about it: "200 OK" is about the reading then.
 */
internal fun turnedIntoARead(answer: Response, method: String): Boolean = answer.request.method != method
