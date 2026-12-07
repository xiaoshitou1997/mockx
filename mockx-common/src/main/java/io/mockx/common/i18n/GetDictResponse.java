package io.mockx.common.i18n;

import java.util.List;

/**
 * 字典渲染结果载体：GetDict 动作载体，data 闭集成员
 */
public record GetDictResponse(List<Option> options) {
}
