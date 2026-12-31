import { Channel, DeclineCode, PaymentStatus } from './models';

export const STATUS_LABEL: Record<PaymentStatus, string> = {
  EN_ATTENTE: 'En attente',
  AUTORISEE: 'Autorisé',
  REFUSEE: 'Refusé',
  ANNULEE: 'Annulé',
  CAPTUREE: 'Encaissé',
  REMBOURSEE: 'Remboursé',
};

export const DECLINE_LABEL: Record<DeclineCode, string> = {
  SOLDE_INSUFFISANT: 'Solde insuffisant',
  CARTE_BLOQUEE: 'Carte bloquée',
  CARTE_EXPIREE: 'Carte expirée',
  PLAFOND_DEPASSE: 'Plafond de la carte dépassé',
  OTP_INVALIDE: 'Code de confirmation invalide',
  SUSPICION_FRAUDE: 'Paiement suspect, refusé par prudence',
  BANQUE_INDISPONIBLE: 'Banque indisponible',
};

export const CHANNEL_LABEL: Record<Channel, string> = {
  ONLINE: 'En ligne',
  TERMINAL: 'Terminal',
  WALLET: 'Portefeuille mobile',
};

/** Classe CSS d'une pastille de statut (voir styles.css). */
export function statusChip(status: PaymentStatus): string {
  switch (status) {
    case 'CAPTUREE':
    case 'AUTORISEE':
      return 'ok';
    case 'REFUSEE':
      return 'bad';
    case 'EN_ATTENTE':
      return 'warn';
    default:
      return 'neutral';
  }
}

export function declineText(code: DeclineCode | null): string {
  return code ? (DECLINE_LABEL[code] ?? code) : '';
}
