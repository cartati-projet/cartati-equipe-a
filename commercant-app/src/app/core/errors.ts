import { HttpErrorResponse } from '@angular/common/http';
import { ProblemBody } from './models';

const MESSAGES: Record<string, string> = {
  UNAUTHENTICATED: 'Votre session a expiré. Reconnectez-vous.',
  FORBIDDEN: "Cette action n'est pas autorisée pour votre profil.",
  PASSWORD_CHANGE_REQUIRED: 'Vous devez changer votre mot de passe avant de continuer.',
  INVALID_CREDENTIALS: 'Numéro de téléphone ou mot de passe incorrect.',
  ACCOUNT_BLOCKED: 'Votre compte est bloqué après plusieurs échecs de connexion. Contactez votre agence.',
  FORBIDDEN_OPERATION: "Cette action n'est pas autorisée pour votre profil.",
  INVALID_PASSWORD_CHANGE: 'Le mot de passe actuel est incorrect, ou le nouveau est identique à l\'ancien.',
  MALFORMED_REQUEST: 'La demande est illisible.',
  VALIDATION_ERROR: 'Certaines informations sont invalides. Vérifiez votre saisie.',
  PAYMENT_NOT_FOUND: 'Paiement introuvable.',
  TRANSACTION_NOT_FOUND: 'Transaction introuvable.',
  IDEMPOTENCY_CONFLICT: 'Cette demande a déjà été utilisée avec un autre contenu. Recommencez le paiement.',
  INVALID_STATE_TRANSITION: "Cette action n'est pas possible dans l'état actuel du paiement.",
  REFUND_EXCEEDS_CAPTURED: 'Le total des remboursements dépasserait le montant encaissé.',
  SERVICE_UNAVAILABLE: "Le réseau de paiement ne répond pas. Le paiement n'est pas perdu : réessayez, la même demande ne s'exécute qu'une fois.",
  INTERNAL_ERROR: "Une erreur interne s'est produite. Réessayez plus tard.",
};

/** Traduit une erreur HTTP en message français lisible. Ne renvoie jamais le détail technique brut d'un 5xx. */
export function describeError(error: unknown): string {
  if (!(error instanceof HttpErrorResponse)) {
    return "Une erreur inattendue s'est produite.";
  }
  if (error.status === 0) {
    return 'Impossible de joindre le serveur. Vérifiez votre connexion.';
  }
  const body = (error.error ?? {}) as ProblemBody;
  if (body.code && MESSAGES[body.code]) {
    return MESSAGES[body.code];
  }
  if (error.status >= 500) {
    return MESSAGES['INTERNAL_ERROR'];
  }
  if (error.status === 401) {
    return MESSAGES['UNAUTHENTICATED'];
  }
  if (error.status === 429) {
    return 'Trop de tentatives. Patientez un instant.';
  }
  return body.detail ?? "La demande n'a pas pu être traitée.";
}

export function errorCode(error: unknown): string | null {
  if (error instanceof HttpErrorResponse) {
    return ((error.error ?? {}) as ProblemBody).code ?? null;
  }
  return null;
}
