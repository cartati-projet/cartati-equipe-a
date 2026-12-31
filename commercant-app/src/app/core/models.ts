// Types alignés sur acquirer-service (/api/acquirer/**), merchant-service (/api/merchant/**) et user-service (/api/auth/**).
// Tous les montants sont des ENTIERS en centimes. On ne manipule jamais de décimaux pour l'argent.

export type Role = 'CLIENT' | 'AGENT' | 'ADMIN' | 'MERCHANT';
export type Channel = 'ONLINE' | 'TERMINAL' | 'WALLET';
export type PaymentStatus = 'EN_ATTENTE' | 'AUTORISEE' | 'REFUSEE' | 'ANNULEE' | 'CAPTUREE' | 'REMBOURSEE';
export type DeclineCode =
  | 'SOLDE_INSUFFISANT'
  | 'CARTE_BLOQUEE'
  | 'CARTE_EXPIREE'
  | 'PLAFOND_DEPASSE'
  | 'OTP_INVALIDE'
  | 'SUSPICION_FRAUDE'
  | 'BANQUE_INDISPONIBLE';

export interface LoginResponse {
  userId: string;
  role: Role;
  passwordChangeRequired: boolean;
  token: string;
  expiresInSeconds: number;
}

export interface CardInput {
  number: string;
  expiryMonth: number;
  expiryYear: number;
  cvv: string;
}

export interface CreatePaymentRequest {
  amountCents: number;
  currency: string;
  channel: Channel;
  /** Une carte, ou un jeton de portefeuille (canal WALLET seulement). */
  card?: CardInput;
  walletToken?: string;
  autoCapture?: boolean;
}

/** Réponse de l'acquéreur : le numéro de carte est toujours masqué. */
export interface Payment {
  transactionId: string;
  status: PaymentStatus;
  declineCode: DeclineCode | null;
  otpRequired: boolean;
  amountCents: number;
  currency: string;
  channel: Channel;
  cardMasked: string;
  refundedCents: number;
  createdAt: string;
  updatedAt: string;
}

export interface Transaction {
  transactionId: string;
  status: PaymentStatus;
  declineCode: DeclineCode | null;
  amountCents: number;
  refundedCents: number;
  currency: string;
  channel: Channel;
  cardMasked: string;
  createdAt: string;
  updatedAt: string;
}

export interface Page<T> {
  items: T[];
  page: number;
  size: number;
  totalItems: number;
}

export interface DailyStatement {
  date: string;
  currency: string;
  transactionCount: number;
  countByStatus: Record<PaymentStatus, number>;
  capturedCents: number;
  refundedCents: number;
  netCents: number;
}

export interface ProblemBody {
  code?: string;
  detail?: string;
  title?: string;
  errors?: Record<string, string>;
}
