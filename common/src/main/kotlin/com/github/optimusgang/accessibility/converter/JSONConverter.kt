package com.github.optimusgang.accessibility.converter;

import com.github.optimusgang.accessibility.dto.HTMLReport;
import org.json.JSONObject;

public interface JSONConverter {

    HTMLReport convertToHTML(JSONObject jsonObject);
}
