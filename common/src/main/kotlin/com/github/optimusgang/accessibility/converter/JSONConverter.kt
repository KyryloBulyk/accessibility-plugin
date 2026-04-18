package com.github.optimusgang.accessibility.converter

import com.github.optimusgang.accessibility.dto.HTMLReport
import org.json.JSONObject

interface JSONConverter {
    fun convertToHTML(jsonObject: JSONObject): HTMLReport
}

