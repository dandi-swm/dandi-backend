import { request } from "./client";

const PREFIX = "/admin/api";

export type AdminResponse = { adminId: number; email: string; name: string };

export type InquiryCategory = "BUG_REPORT" | "QUESTION" | "SUGGESTION";

export const INQUIRY_CATEGORY_LABELS: Record<InquiryCategory, string> = {
  BUG_REPORT: "버그 신고",
  QUESTION: "질문",
  SUGGESTION: "제안",
};

export type AdminInquirySummary = {
  inquiryId: number;
  userId: number;
  category: InquiryCategory;
  questionTitle: string;
  createdAt: string;
  isAnswered: boolean;
  answeredAt: string | null;
};

export type AdminInquiries = {
  inquiries: AdminInquirySummary[];
  nextCursor: number | null;
  hasNext: boolean;
};

export type AdminInquiry = {
  inquiryId: number;
  userId: number;
  category: InquiryCategory;
  questionTitle: string;
  questionContent: string;
  imageUrl: string | null;
  appVersion: string | null;
  createdAt: string;
  isAnswered: boolean;
  answerTitle: string | null;
  answerContent: string | null;
  answeredAt: string | null;
  answerReadAt: string | null;
};

export type InquiryFilter = {
  category?: InquiryCategory;
  isAnswered?: boolean;
};

export type Nutrition = { calory: number; carbs: number; protein: number; fat: number };

/** 평가 대상 식사. 메뉴명·영양은 평가 당시가 아니라 지금 값이다(사용자가 고쳤을 수 있다). */
export type AdminAnalysisFeedbackMeal = {
  mealId: number;
  name: string;
  mealAt: string;
  nutrition: Nutrition;
  catComment: string | null;
  imageUrl: string;
  deletedAt: string | null;
};

/** 서버의 Language enum 이름. 앱이 X-Language 헤더로 보내는 앱 언어다. */
export type Language = "KO" | "JA" | "EN";

export const LANGUAGE_LABELS: Record<Language, string> = {
  KO: "한국어",
  JA: "일본어",
  EN: "영어",
};

/** 분석 품질을 보는 화면이라 누가 평가했는지(userId)는 서버가 내리지 않는다. */
export type AdminAnalysisFeedback = {
  analysisFeedbackId: number;
  rating: number;
  reason: string | null;
  /** 평가를 등록한 앱 언어. 언어를 알 수 없는 예전 평가는 서버가 KO로 내린다. */
  language: Language;
  createdAt: string;
  meal: AdminAnalysisFeedbackMeal;
};

export type AdminAnalysisFeedbacks = {
  analysisFeedbacks: AdminAnalysisFeedback[];
  nextCursor: number | null;
  hasNext: boolean;
};

export type AnalysisFeedbackFilter = {
  maxRating?: number;
  hasReason?: boolean;
  language?: Language;
};

/** 음식 아이콘. imageUrl은 앱과 같은 규칙(CDN 주소 + /icons/{iconId}.png)의 미리보기 주소다. */
export type AdminIcon = { iconId: number; name: string; imageUrl: string };

export type AdminIcons = { icons: AdminIcon[] };

/** 서버 검사와 같은 값. 화면은 먼저 안내만 하고, 기준은 서버다. */
export const ICON_NAME_MAX = 100;
export const ICON_IMAGE_MAX_BYTES = 512 * 1024;

export type RoomItemCategory = "BACKGROUND" | "BED" | "CAT_WHEEL" | "RUG" | "ETC";

export const ROOM_ITEM_CATEGORY_LABELS: Record<RoomItemCategory, string> = {
  BACKGROUND: "배경",
  BED: "침대",
  CAT_WHEEL: "캣휠",
  RUG: "러그",
  ETC: "소품",
};

/**
 * 마이룸 아이템(상품). price가 null이면 상점에서 팔지 않는 아이템(보상 전용)이다.
 * imageUrl은 앱과 같은 규칙(CDN 주소 + /items/{itemId}.webp)의 미리보기 주소다.
 */
export type AdminRoomItem = {
  itemId: number;
  name: string;
  price: number | null;
  category: RoomItemCategory;
  imageUrl: string;
  createdAt: string;
};

export type AdminRoomItems = { roomItems: AdminRoomItem[] };

export type CreateRoomItemInput = { name: string; price: number | null; category: RoomItemCategory; image: File };

/** 서버 검사와 같은 값. 화면은 먼저 안내만 하고, 기준은 서버다. */
export const ROOM_ITEM_NAME_MAX = 100;
export const ROOM_ITEM_IMAGE_MAX_BYTES = 5 * 1024 * 1024;

export type GoogleClientResponse = { clientId: string };

/** 어드민 웹용 Google 클라이언트 ID. 공개 값이라 로그인 전에 받는다(빌드 시점에 박지 않고 백엔드 설정 하나만 쓴다). */
export const getGoogleClient = () => request<GoogleClientResponse>(`${PREFIX}/auth/google-client`);

export const login = (idToken: string) =>
  request<AdminResponse>(`${PREFIX}/auth/login`, { method: "POST", body: JSON.stringify({ idToken }) });

export const logout = () => request<void>(`${PREFIX}/auth/logout`, { method: "POST" });

export const getMe = () => request<AdminResponse>(`${PREFIX}/me`);

export function getInquiries(filter: InquiryFilter, cursor: number | null, size = 20) {
  const params = new URLSearchParams({ size: String(size) });
  if (filter.category) params.set("category", filter.category);
  if (filter.isAnswered !== undefined) params.set("isAnswered", String(filter.isAnswered));
  if (cursor !== null) params.set("cursor", String(cursor));

  return request<AdminInquiries>(`${PREFIX}/inquiries?${params}`);
}

export function getAnalysisFeedbacks(filter: AnalysisFeedbackFilter, cursor: number | null, size = 20) {
  const params = new URLSearchParams({ size: String(size) });
  if (filter.maxRating !== undefined) params.set("maxRating", String(filter.maxRating));
  if (filter.hasReason !== undefined) params.set("hasReason", String(filter.hasReason));
  if (filter.language !== undefined) params.set("language", filter.language);
  if (cursor !== null) params.set("cursor", String(cursor));

  return request<AdminAnalysisFeedbacks>(`${PREFIX}/analysis-feedbacks?${params}`);
}

export const getInquiry = (inquiryId: number) => request<AdminInquiry>(`${PREFIX}/inquiries/${inquiryId}`);

export const updateAnswer = (inquiryId: number, answerTitle: string, answerContent: string) =>
  request<AdminInquiry>(`${PREFIX}/inquiries/${inquiryId}/answer`, {
    method: "PUT",
    body: JSON.stringify({ answerTitle, answerContent }),
  });

export const getIcons = () => request<AdminIcons>(`${PREFIX}/icons`);

export function createIcon(name: string, image: File) {
  const body = new FormData();
  body.append("name", name);
  body.append("image", image);

  return request<AdminIcon>(`${PREFIX}/icons`, { method: "POST", body });
}

export const updateIconName = (iconId: number, name: string) =>
  request<AdminIcon>(`${PREFIX}/icons/${iconId}`, { method: "PATCH", body: JSON.stringify({ name }) });

export function updateIconImage(iconId: number, image: File) {
  const body = new FormData();
  body.append("image", image);

  return request<AdminIcon>(`${PREFIX}/icons/${iconId}/image`, { method: "PUT", body });
}

export function getRoomItems(category?: RoomItemCategory) {
  const params = new URLSearchParams();
  if (category) params.set("category", category);

  return request<AdminRoomItems>(`${PREFIX}/room-items?${params}`);
}

export function createRoomItem({ name, price, category, image }: CreateRoomItemInput) {
  const body = new FormData();
  body.append("name", name);
  // 가격을 보내지 않으면 서버가 비매품(null)으로 만든다.
  if (price !== null) body.append("price", String(price));
  body.append("category", category);
  body.append("image", image);

  return request<AdminRoomItem>(`${PREFIX}/room-items`, { method: "POST", body });
}

/** 이름과 가격을 보낸 값으로 통째로 바꾼다(PUT). 둘 다 보내고, price가 null이면 비매품으로 바뀐다. */
export const updateRoomItem = (itemId: number, name: string, price: number | null) =>
  request<AdminRoomItem>(`${PREFIX}/room-items/${itemId}`, { method: "PUT", body: JSON.stringify({ name, price }) });

export function updateRoomItemImage(itemId: number, image: File) {
  const body = new FormData();
  body.append("image", image);

  return request<AdminRoomItem>(`${PREFIX}/room-items/${itemId}/image`, { method: "PUT", body });
}

/** 상품의 구성품. imageUrl은 앱과 같은 규칙(CDN 주소 + /items/{itemId}.webp)의 미리보기 주소다. */
export type AdminProductItem = { itemId: number; name: string; listPrice: number; imageUrl: string };

/**
 * 상품(판매 단위). 구성품이 하나면 단품, 여럿이면 세트다. price는 1개 정가이고, 할인가는 프로모션이 정한다.
 * 정가·분류·구성품·대표 구성품은 만든 뒤 바꿀 수 없다.
 */
export type AdminProduct = {
  productId: number;
  name: string;
  category: RoomItemCategory;
  representativeItemId: number;
  imageUrl: string;
  price: number;
  isLimited: boolean;
  saleStartsAt: string;
  saleEndsAt: string | null;
  purchaseLimit: number | null;
  salesCount: number;
  items: AdminProductItem[];
  createdAt: string;
};

export type AdminProducts = { products: AdminProduct[] };

export type CreateProductInput = {
  name: string;
  category: RoomItemCategory;
  representativeItemId: number;
  price: number;
  isLimited: boolean;
  saleStartsAt: string;
  saleEndsAt: string | null;
  purchaseLimit: number | null;
  items: { itemId: number; listPrice: number }[];
};

export type UpdateProductInput = {
  name: string;
  isLimited: boolean;
  saleStartsAt: string;
  saleEndsAt: string | null;
  purchaseLimit: number | null;
};

/** 서버 검사와 같은 값. 화면은 먼저 안내만 하고, 기준은 서버다. */
export const PRODUCT_NAME_MAX = 100;
export const PRODUCT_ITEMS_MAX = 20;

export function getProducts(category?: RoomItemCategory) {
  const params = new URLSearchParams();
  if (category) params.set("category", category);

  return request<AdminProducts>(`${PREFIX}/products?${params}`);
}

export const createProduct = (input: CreateProductInput) =>
  request<AdminProduct>(`${PREFIX}/products`, { method: "POST", body: JSON.stringify(input) });

/** 이름·기간 한정·판매 기간·1인 구매 한도를 보낸 값으로 통째로 바꾼다(PUT). 판매 중지는 saleEndsAt에 지금 시각을 보낸다. */
export const updateProduct = (productId: number, input: UpdateProductInput) =>
  request<AdminProduct>(`${PREFIX}/products/${productId}`, { method: "PUT", body: JSON.stringify(input) });

export type PromotionCategory = "NEW_USER" | "FIRST_PURCHASE" | "RETURNING_USER" | "DAILY" | "GENERAL";

export const PROMOTION_CATEGORY_LABELS: Record<PromotionCategory, string> = {
  NEW_USER: "신입 집사",
  FIRST_PURCHASE: "첫 구매",
  RETURNING_USER: "복귀 집사",
  DAILY: "오늘의 할인",
  GENERAL: "모든 사용자",
};

/** 프로모션에 진열한 상품. purchasePrice는 이 프로모션의 할인율만 적용한 1개 결제가다. */
export type AdminPromotionProduct = {
  productId: number;
  name: string;
  imageUrl: string;
  listPrice: number;
  purchasePrice: number;
  saleStartsAt: string;
  saleEndsAt: string | null;
};

/** 프로모션. discountRate가 null이면 할인 없이 상품만 묶는다. category(대상)는 만든 뒤 바꿀 수 없다. */
export type AdminPromotion = {
  promotionId: number;
  name: string;
  category: PromotionCategory;
  discountRate: number | null;
  startsAt: string;
  endsAt: string | null;
  products: AdminPromotionProduct[];
  createdAt: string;
};

export type AdminPromotions = { promotions: AdminPromotion[] };

export type CreatePromotionInput = {
  name: string;
  category: PromotionCategory;
  discountRate: number | null;
  startsAt: string;
  endsAt: string | null;
  productIds: number[];
};

export type UpdatePromotionInput = {
  name: string;
  discountRate: number | null;
  startsAt: string;
  endsAt: string | null;
};

/** 서버 검사와 같은 값. 화면은 먼저 안내만 하고, 기준은 서버다. */
export const PROMOTION_NAME_MAX = 100;
export const PROMOTION_PRODUCTS_MAX = 100;

export const getPromotions = () => request<AdminPromotions>(`${PREFIX}/promotions`);

export const createPromotion = (input: CreatePromotionInput) =>
  request<AdminPromotion>(`${PREFIX}/promotions`, { method: "POST", body: JSON.stringify(input) });

/** 이름·할인율·기간을 보낸 값으로 통째로 바꾼다(PUT). 끝낼 때는 endsAt에 지금 시각을 보낸다. */
export const updatePromotion = (promotionId: number, input: UpdatePromotionInput) =>
  request<AdminPromotion>(`${PREFIX}/promotions/${promotionId}`, { method: "PUT", body: JSON.stringify(input) });

/** 진열 상품을 보낸 목록으로 통째로 바꾼다. 목록 순서가 진열 순서다. */
export const updatePromotionProducts = (promotionId: number, productIds: number[]) =>
  request<AdminPromotion>(`${PREFIX}/promotions/${promotionId}/products`, {
    method: "PUT",
    body: JSON.stringify({ productIds }),
  });

/** 앱 RichText가 아는 색 토큰. 서버도 이 값만 받는다. */
export type SduiColor =
  | "contentPrimary"
  | "contentSecondary"
  | "contentTertiary"
  | "contentQuiet"
  | "contentDisabled"
  | "contentBrand"
  | "contentVoice"
  | "contentDanger"
  | "contentPromo"
  | "contentOnInverse";

/** 디자인 시스템(흰 바탕 기준)의 색 값. 어드민 화면에서 견본을 그릴 때만 쓰고, 서버에는 토큰 이름을 보낸다. */
export const SDUI_COLOR_HEXES: Record<SduiColor, string> = {
  contentPrimary: "#262626",
  contentSecondary: "#686868",
  contentTertiary: "#939393",
  contentQuiet: "#A5A5A5",
  contentDisabled: "#C0C0C0",
  contentBrand: "#43855D",
  contentVoice: "#243329",
  contentDanger: "#EA3348",
  contentPromo: "#DC7E19",
  contentOnInverse: "#FFFFFF",
};

/**
 * 추천 탭 배너. 프로모션 하나를 알린다. imageUrl은 CDN 주소 + 저장한 이미지 키다.
 * description이 null이면 descriptionColor도 null이다. endsAt이 null이면 내릴 때까지 노출한다.
 */
export type AdminShopBanner = {
  bannerId: number;
  promotionId: number;
  promotionName: string;
  imageUrl: string;
  title: string;
  description: string | null;
  titleColor: SduiColor;
  descriptionColor: SduiColor | null;
  displayOrder: number;
  startsAt: string;
  endsAt: string | null;
  adminId: number;
  createdAt: string;
  updatedAt: string;
};

export type AdminShopBanners = { shopBanners: AdminShopBanner[] };

export type UpdateShopBannerInput = {
  title: string;
  description: string | null;
  titleColor: SduiColor;
  descriptionColor: SduiColor | null;
  displayOrder: number;
  startsAt: string;
  endsAt: string | null;
};

export type CreateShopBannerInput = UpdateShopBannerInput & { promotionId: number; image: File };

/** 서버 검사와 같은 값. 화면은 먼저 안내만 하고, 기준은 서버다. */
export const SHOP_BANNER_TITLE_MAX = 100;
export const SHOP_BANNER_DESCRIPTION_MAX = 255;
export const SHOP_BANNER_IMAGE_MAX_BYTES = 5 * 1024 * 1024;

export const getShopBanners = () => request<AdminShopBanners>(`${PREFIX}/shop-banners`);

/** 글자 값은 JSON 칸(request), 이미지는 파일 칸(image)으로 보낸다. */
export function createShopBanner({ image, ...input }: CreateShopBannerInput) {
  const body = new FormData();
  body.append("request", new Blob([JSON.stringify(input)], { type: "application/json" }));
  body.append("image", image);

  return request<AdminShopBanner>(`${PREFIX}/shop-banners`, { method: "POST", body });
}

/** 제목·설명·글자색·노출 순서·기간을 보낸 값으로 통째로 바꾼다(PUT). 내릴 때는 endsAt에 지금 시각을 보낸다. */
export const updateShopBanner = (bannerId: number, input: UpdateShopBannerInput) =>
  request<AdminShopBanner>(`${PREFIX}/shop-banners/${bannerId}`, { method: "PUT", body: JSON.stringify(input) });

/** 새 키에 올리므로 imageUrl이 바뀌고 CDN 반영을 기다리지 않는다. */
export function updateShopBannerImage(bannerId: number, image: File) {
  const body = new FormData();
  body.append("image", image);

  return request<AdminShopBanner>(`${PREFIX}/shop-banners/${bannerId}/image`, { method: "PUT", body });
}

export type ItemPurchaseLineStatus = "NOT_CLAIMED" | "CLAIMED" | "REFUNDED";

export const ITEM_PURCHASE_LINE_STATUS_LABELS: Record<ItemPurchaseLineStatus, string> = {
  NOT_CLAIMED: "받기 전",
  CLAIMED: "받음",
  REFUNDED: "환불함",
};

export type AdminItemPurchaseLine = {
  itemPurchaseLineId: number;
  itemName: string;
  listPrice: number;
  status: ItemPurchaseLineStatus;
  /** 지금 장착 중인지. 장착한 적이 있는지는 환불 미리 보기의 EQUIPPED로 안다. */
  isEquipped: boolean;
};

export type AdminItemPurchaseRefund = {
  itemPurchaseRefundId: number;
  coinQuantity: number;
  reason: string;
  createdAt: string;
};

export type AdminItemPurchaseProduct = {
  itemPurchaseProductId: number;
  productName: string;
  listPrice: number;
  purchasePrice: number;
  lines: AdminItemPurchaseLine[];
  refunds: AdminItemPurchaseRefund[];
};

export type AdminItemPurchase = {
  itemPurchaseId: number;
  /** 구매한 사용자. 모든 사용자의 구매를 볼 때 누구의 구매인지 보여 주고 그 사용자로 거르는 데 쓴다. */
  userId: number;
  purchasePrice: number;
  createdAt: string;
  products: AdminItemPurchaseProduct[];
};

export type AdminItemPurchases = {
  itemPurchases: AdminItemPurchase[];
  nextCursor: number | null;
  hasNext: boolean;
};

/** userId가 null이면 모든 사용자의 구매를 최신순으로 준다. */
export function getItemPurchases(userId: number | null, cursor: number | null, size = 20) {
  const params = new URLSearchParams({ size: String(size) });
  if (userId !== null) params.set("userId", String(userId));
  if (cursor !== null) params.set("cursor", String(cursor));

  return request<AdminItemPurchases>(`${PREFIX}/item-purchases?${params}`);
}

export type RefundPolicyExceptionCategory = "PERIOD_EXPIRED" | "EQUIPPED" | "ZERO_COIN";

export const REFUND_POLICY_EXCEPTION_LABELS: Record<RefundPolicyExceptionCategory, string> = {
  PERIOD_EXPIRED: "환불 기간이 지남",
  EQUIPPED: "장착한 적 있음",
  ZERO_COIN: "돌려줄 코인이 0",
};

export type ItemPurchaseRefundLinePreview = {
  itemPurchaseLineId: number;
  policyExceptions: RefundPolicyExceptionCategory[];
};

export type ItemPurchaseRefundPreview = {
  coinQuantity: number;
  policyExceptions: RefundPolicyExceptionCategory[];
  lines: ItemPurchaseRefundLinePreview[];
};

export type CreateItemPurchaseRefundInput = {
  itemPurchaseLineIds: number[];
  reason: string;
  /** 미리 보기에서 본 돌려줄 코인. 다시 계산한 금액과 다르면 서버가 409로 거부한다. */
  expectedCoinQuantity: number;
  isPolicyException: boolean;
};

export type ItemPurchaseRefund = { itemPurchaseRefundId: number; coinQuantity: number; balance: number };

// 백엔드 CreateItemPurchaseRefundRequest와 같은 값
export const REFUND_REASON_MAX = 255;

export function getRefundPreview(itemPurchaseProductId: number, itemPurchaseLineIds: number[]) {
  const params = new URLSearchParams(itemPurchaseLineIds.map((id) => ["itemPurchaseLineIds", String(id)]));

  return request<ItemPurchaseRefundPreview>(`${PREFIX}/item-purchase-products/${itemPurchaseProductId}/refund-preview?${params}`);
}

export const createRefund = (itemPurchaseProductId: number, input: CreateItemPurchaseRefundInput) =>
  request<ItemPurchaseRefund>(`${PREFIX}/item-purchase-products/${itemPurchaseProductId}/refunds`, {
    method: "POST",
    body: JSON.stringify(input),
  });

export type DevicePlatform = "ANDROID" | "IOS";

export const DEVICE_PLATFORM_LABELS: Record<DevicePlatform, string> = {
  ANDROID: "Android",
  IOS: "iOS",
};

// 백엔드 SendAppUpdatePushRequest와 같은 규칙
export const APP_VERSION_PATTERN = /^[0-9]+(\.[0-9]+){1,3}$/;

export type AppUpdatePushResult = {
  targetCount: number;
  sentCount: number;
  successCount: number;
  invalidCount: number;
  retryableCount: number;
};

export const sendAppUpdatePushes = (platform: DevicePlatform, appVersion: string) =>
  request<AppUpdatePushResult>(`${PREFIX}/app-update-pushes`, {
    method: "POST",
    body: JSON.stringify({ platform, appVersion }),
  });
