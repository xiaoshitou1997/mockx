package io.mockx.common.web;

import io.mockx.common.error.ErrorCode;
import org.springframework.http.converter.HttpMessageNotReadableException;

public interface UnreadableBodyCodeResolver {

    ErrorCode resolve(HttpMessageNotReadableException ex);
}
