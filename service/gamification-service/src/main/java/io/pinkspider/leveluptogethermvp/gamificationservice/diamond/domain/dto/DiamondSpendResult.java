package io.pinkspider.leveluptogethermvp.gamificationservice.diamond.domain.dto;

/**
 * 블루를 먼저 쓰고 모자란 만큼 핑크를 쓴 차감의 결과.
 *
 * @param blueSpent 블루 다이아에서 나간 양
 * @param pinkSpent 핑크 다이아에서 나간 양
 * @param blueBalance 차감 뒤 블루 잔액
 * @param pinkBalance 차감 뒤 핑크 잔액
 */
public record DiamondSpendResult(int blueSpent, int pinkSpent, int blueBalance, int pinkBalance) {}
